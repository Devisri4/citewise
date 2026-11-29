package com.devisri.citewise.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devisri.citewise.FakeChatModel;
import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.plan.Planner.ResearchPlan;
import com.devisri.citewise.plan.Planner.SubQuestion;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.TransientAiException;

class PlannerTest {

    private static Planner plannerReplying(String json) {
        return new Planner(ChatClient.builder(FakeChatModel.replying(json)));
    }

    @Test
    void turnsTheModelsJsonIntoAPlan() {
        var planner = plannerReplying("""
                {"title":"Kafka or RabbitMQ","subQuestions":[
                  {"question":"How do they differ in design?","searchQuery":"kafka rabbitmq design","sources":["wikipedia","hackernews"]},
                  {"question":"What does research say about throughput?","searchQuery":"kafka throughput","sources":["arxiv"]}]}
                """);

        ResearchPlan plan = planner.plan("Kafka vs RabbitMQ for event-driven systems?");

        assertThat(plan.title()).isEqualTo("Kafka or RabbitMQ");
        assertThat(plan.subQuestions()).hasSize(2);
        assertThat(plan.subQuestions().get(0).sources()).containsExactly("wikipedia", "hackernews");
        assertThat(plan.subQuestions().get(1).searchQuery()).isEqualTo("kafka throughput");
    }

    @Test
    void sendsTheQuestionAndTheListOfSourcesToTheModel() {
        var model = FakeChatModel.replying("{\"title\":\"t\",\"subQuestions\":[]}");

        new Planner(ChatClient.builder(model)).plan("Is event sourcing worth the complexity?");

        var prompt = model.prompts().get(0);
        // Spring AI adds JSON-format instructions after the question
        assertThat(FakeChatModel.userText(prompt)).startsWith("Is event sourcing worth the complexity?");
        assertThat(FakeChatModel.systemText(prompt)).contains("hackernews", "stackexchange", "sub-questions");
    }

    @Test
    void capsRepairsAndDeduplicatesWhatTheModelSent() {
        var messy = new ResearchPlan("  ", List.of(
                new SubQuestion("  First?  ", null, List.of("ARXIV", "evil.com", "arxiv", "github", "wikipedia", "hackernews")),
                new SubQuestion("first?", "dup", List.of("github")),            // duplicate (ignoring case)
                new SubQuestion("", "empty", List.of("github")),                // blank
                new SubQuestion("Second?", "second", List.of("not-a-source")),  // no valid source -> all sources
                new SubQuestion("Third?", "x".repeat(300), List.of()),
                new SubQuestion("Fourth?", "four", List.of("openalex")),
                new SubQuestion("Fifth?", "five", List.of("openalex")),
                new SubQuestion("Sixth?", "six", List.of("openalex"))));         // over the cap of 5

        ResearchPlan plan = Planner.clean(messy, "Original question here");

        assertThat(plan.title()).isEqualTo("Original question here");
        assertThat(plan.subQuestions()).extracting(SubQuestion::question)
                .containsExactly("First?", "Second?", "Third?", "Fourth?", "Fifth?");
        var first = plan.subQuestions().get(0);
        assertThat(first.searchQuery()).isEqualTo("First?");                       // missing query -> the question
        assertThat(first.sources()).containsExactly("arxiv", "github", "wikipedia"); // known only, no duplicates, max 3
        assertThat(plan.subQuestions().get(1).sources()).isEqualTo(Planner.KNOWN_SOURCES);
        assertThat(plan.subQuestions().get(2).searchQuery()).hasSize(100);
    }

    @Test
    void fallsBackToTheOriginalQuestionWhenTheModelReturnsNothingUsable() {
        ResearchPlan plan = plannerReplying("{\"title\":\"\",\"subQuestions\":[]}").plan("What is a bloom filter used for?");

        assertThat(plan.subQuestions()).hasSize(1);
        assertThat(plan.subQuestions().get(0).question()).isEqualTo("What is a bloom filter used for?");
        assertThat(plan.subQuestions().get(0).sources()).isEqualTo(Planner.KNOWN_SOURCES);
    }

    @Test
    void aTemporaryAiFailureBecomesATemporaryAiException() {
        var planner = new Planner(ChatClient.builder(FakeChatModel.failing(new TransientAiException("HTTP 429 - rate limit"))));

        assertThatThrownBy(() -> planner.plan("anything at all here"))
                .isInstanceOf(AiException.class)
                .satisfies(e -> assertThat(((AiException) e).isTemporary()).isTrue());
    }

    @Test
    void unreadableModelOutputBecomesAnAiExceptionNotACrash() {
        assertThatThrownBy(() -> plannerReplying("this is not json").plan("anything at all here"))
                .isInstanceOf(AiException.class);
    }
}
