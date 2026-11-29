package com.devisri.citewise.research;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devisri.citewise.FakeChatModel;
import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.plan.Planner.ResearchPlan;
import com.devisri.citewise.plan.Planner.SubQuestion;
import com.devisri.citewise.source.Source;
import com.devisri.citewise.source.SourceDocument;
import com.devisri.citewise.source.SourceException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;

class ResearcherTest {

    private static final ResearchProperties PROPS = new ResearchProperties(6, 3, 2);

    private static SourceDocument doc(String source, String title, String text) {
        return new SourceDocument(source, title, "https://example.org/" + source + "/" + title.replace(' ', '-'), text, "");
    }

    private static Source source(String name, BiFunction<String, Integer, List<SourceDocument>> search) {
        return new Source() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public List<SourceDocument> search(String query, int limit) {
                return search.apply(query, limit);
            }
        };
    }

    private static Researcher researcher(FakeChatModel model, Source... sources) {
        return new Researcher(List.of(sources), new NoteExtractor(ChatClient.builder(model)), PROPS);
    }

    private static ResearchPlan plan(SubQuestion... questions) {
        return new ResearchPlan("Title", List.of(questions));
    }

    /** Extractor reply: quote the first sentence of document 1 of whatever it was given. */
    private static final String QUOTE_FIRST = """
            {"notes":[{"doc":1,"quote":"Kafka is a distributed event store and platform","point":"Defines Kafka"}]}
            """;

    @Test
    void researchesEverySubQuestionAndNumbersTheNotesInOrder() {
        var wiki = source("wikipedia", (q, n) -> List.of(doc("wikipedia", "Kafka " + q, "Kafka is a distributed event store and platform. More.")));
        var model = new FakeChatModel(p -> QUOTE_FIRST);
        var progress = Collections.synchronizedList(new ArrayList<String>());

        ResearchResult result = researcher(model, wiki).research(plan(
                new SubQuestion("What is Kafka?", "alpha", List.of("wikipedia")),
                new SubQuestion("How does it scale?", "beta", List.of("wikipedia"))), (stage, msg) -> progress.add(stage));

        assertThat(result.notes()).extracting(Note::id).containsExactly("N1", "N2");
        assertThat(result.notes()).extracting(Note::subQuestion).containsExactly("What is Kafka?", "How does it scale?");
        assertThat(result.documents()).hasSize(2).containsKeys(
                "https://example.org/wikipedia/Kafka-alpha", "https://example.org/wikipedia/Kafka-beta");
        assertThat(result.warnings()).isEmpty();
        assertThat(progress).contains("searching", "reading");
    }

    @Test
    void sourcesAndSubQuestionsReallyRunAtTheSameTime() {
        // Each search waits until a second search has started. One after another this could never finish.
        var barrier = new CyclicBarrier(3);
        BiFunction<String, Integer, List<SourceDocument>> waitsForPeers = (q, n) -> {
            try {
                barrier.await(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new SourceException("not parallel: " + e);
            }
            return List.of(doc("wikipedia", "Kafka " + q, "Kafka is a distributed event store and platform."));
        };
        var model = new FakeChatModel(p -> QUOTE_FIRST);

        ResearchResult result = researcher(model, source("wikipedia", waitsForPeers), source("arxiv", waitsForPeers)).research(plan(
                new SubQuestion("one?", "one", List.of("wikipedia")),
                new SubQuestion("two?", "two", List.of("arxiv")),
                new SubQuestion("three?", "three", List.of("wikipedia"))), ProgressListener.NONE);

        assertThat(result.warnings()).isEmpty();
        assertThat(result.notes()).hasSize(3);
    }

    @Test
    void aSourceThatFailsIsSkippedWithAWarning() {
        var good = source("wikipedia", (q, n) -> List.of(doc("wikipedia", "Kafka", "Kafka is a distributed event store and platform.")));
        var broken = source("arxiv", (q, n) -> {
            throw new SourceException("arxiv answered with status 503");
        });
        var model = new FakeChatModel(p -> QUOTE_FIRST);

        ResearchResult result = researcher(model, good, broken).research(plan(
                new SubQuestion("What is Kafka?", "kafka", List.of("arxiv", "wikipedia"))), ProgressListener.NONE);

        assertThat(result.notes()).hasSize(1);
        assertThat(result.warnings()).containsExactly("Could not read arxiv (it may be down or rate limited).");
    }

    @Test
    void inventedQuotesNeverBecomeNotes() {
        var wiki = source("wikipedia", (q, n) -> List.of(doc("wikipedia", "Kafka", "Kafka is a distributed event store and platform.")));
        var model = FakeChatModel.replying("""
                {"notes":[{"doc":1,"quote":"Kafka was written by aliens in 1850 for telegraphs","point":"Made up"}]}""");

        ResearchResult result = researcher(model, wiki).research(plan(
                new SubQuestion("What is Kafka?", "kafka", List.of("wikipedia"))), ProgressListener.NONE);

        assertThat(result.notes()).isEmpty();
        assertThat(result.documents()).hasSize(1);
    }

    @Test
    void whenOneSubQuestionFailsInTheAiTheOthersStillCount() {
        var wiki = source("wikipedia", (q, n) -> List.of(doc("wikipedia", "Kafka " + q, "Kafka is a distributed event store and platform.")));
        var model = new FakeChatModel(p ->
                FakeChatModel.userText(p).contains("broken?") ? new NonTransientAiException("HTTP 400 - bad") : QUOTE_FIRST);

        ResearchResult result = researcher(model, wiki).research(plan(
                new SubQuestion("broken?", "alpha", List.of("wikipedia")),
                new SubQuestion("fine?", "beta", List.of("wikipedia"))), ProgressListener.NONE);

        assertThat(result.notes()).hasSize(1);
        assertThat(result.notes().get(0).subQuestion()).isEqualTo("fine?");
        assertThat(result.warnings()).anyMatch(w -> w.contains("less complete"));
    }

    @Test
    void whenNothingWorksBecauseOfTheAiTheUserGetsTheAiReason() {
        var wiki = source("wikipedia", (q, n) -> List.of(doc("wikipedia", "Kafka", "Kafka is a distributed event store and platform.")));
        var model = FakeChatModel.failing(new NonTransientAiException("HTTP 401 - invalid_api_key"));

        assertThatThrownBy(() -> researcher(model, wiki).research(plan(
                new SubQuestion("What is Kafka?", "kafka", List.of("wikipedia"))), ProgressListener.NONE))
                .isInstanceOf(AiException.class).hasMessageContaining("GROQ_API_KEY");
    }

    @Test
    void whenNoSourceHasAnythingTheResultIsEmptyWithoutCallingTheAi() {
        var empty = source("wikipedia", (q, n) -> List.of());
        var model = FakeChatModel.replying("{}");

        ResearchResult result = researcher(model, empty).research(plan(
                new SubQuestion("What is Kafka?", "kafka", List.of("wikipedia"))), ProgressListener.NONE);

        assertThat(result.notes()).isEmpty();
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    void anUnknownSourceNameInThePlanIsIgnored() {
        var model = FakeChatModel.replying("{}");

        ResearchResult result = researcher(model).research(plan(
                new SubQuestion("What is Kafka?", "kafka", List.of("wikipedia"))), ProgressListener.NONE);

        assertThat(result.notes()).isEmpty();
    }

    @Test
    void fallbackQueriesAreTheFullQueryThenTwoWordsThenOneWord() {
        assertThat(Researcher.withFallbacks("Kafka RabbitMQ architecture differences"))
                .containsExactly("Kafka RabbitMQ architecture differences", "Kafka RabbitMQ", "Kafka");
        assertThat(Researcher.withFallbacks("  Kafka  RabbitMQ ")).containsExactly("Kafka RabbitMQ", "Kafka");
        assertThat(Researcher.withFallbacks("Kafka")).containsExactly("Kafka");
        assertThat(Researcher.withFallbacks("")).isEmpty();
        assertThat(Researcher.withFallbacks(null)).isEmpty();
    }

    @Test
    void anEmptySearchIsRetriedWithFewerWordsButAnErrorIsNot() {
        var tried = Collections.synchronizedList(new ArrayList<String>());
        var picky = source("wikipedia", (q, n) -> {
            tried.add(q);
            return q.equals("Kafka RabbitMQ")
                    ? List.of(doc("wikipedia", "Kafka", "Kafka is a distributed event store and platform."))
                    : List.of();
        });
        var broken = source("arxiv", (q, n) -> {
            tried.add("arxiv:" + q);
            throw new SourceException("429");
        });

        ResearchResult result = researcher(new FakeChatModel(p -> QUOTE_FIRST), picky, broken).research(plan(
                new SubQuestion("Compare?", "Kafka RabbitMQ architecture differences", List.of("wikipedia", "arxiv"))),
                ProgressListener.NONE);

        assertThat(result.notes()).hasSize(1);
        assertThat(tried).contains("Kafka RabbitMQ architecture differences", "Kafka RabbitMQ")
                .doesNotContain("Kafka")
                .filteredOn(s -> s.startsWith("arxiv:")).hasSize(1);
        assertThat(result.warnings()).anyMatch(w -> w.contains("arxiv"));
    }

    @Test
    void interleaveTakesOneDocumentFromEachSourceInTurnAndSkipsDuplicates() {
        Map<String, List<SourceDocument>> found = new LinkedHashMap<>();
        found.put("a", List.of(doc("a", "a1", "t"), doc("a", "a2", "t"), doc("a", "a3", "t")));
        found.put("b", List.of(doc("b", "b1", "t")));
        found.put("c", List.of(doc("a", "a1", "t"), doc("c", "c2", "t")));   // first one repeats a1's URL

        List<SourceDocument> chosen = Researcher.interleave(found, 5);

        assertThat(chosen).extracting(SourceDocument::title).containsExactly("a1", "b1", "a2", "c2", "a3");
        assertThat(Researcher.interleave(found, 2)).hasSize(2);
    }
}
