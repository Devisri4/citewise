package com.devisri.citewise.research;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devisri.citewise.FakeChatModel;
import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.source.SourceDocument;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;

class NoteExtractorTest {

    private static final SourceDocument KAFKA = new SourceDocument("wikipedia", "Apache Kafka",
            "https://en.wikipedia.org/wiki/Apache_Kafka",
            "Apache Kafka is a distributed event store and stream-processing platform. It is written in Java and Scala.", "");
    private static final SourceDocument PAPER = new SourceDocument("arxiv", "Kafka versus RabbitMQ",
            "https://arxiv.org/abs/1709.00333",
            "Both systems offer high throughput, but RabbitMQ gives lower latency for small messages.", "");

    private static NoteExtractor extractorReplying(String json) {
        return new NoteExtractor(ChatClient.builder(FakeChatModel.replying(json)));
    }

    @Test
    void keepsOnlyNotesWhoseQuoteIsReallyInTheCitedDocument() {
        var extractor = extractorReplying("""
                {"notes":[
                  {"doc":1,"quote":"Apache Kafka is a distributed event store and stream-processing platform","point":"Defines Kafka"},
                  {"doc":2,"quote":"RabbitMQ gives lower latency for small messages","point":"Latency comparison"},
                  {"doc":1,"quote":"Kafka was created at LinkedIn in 2011 by three engineers","point":"Invented by the model"},
                  {"doc":2,"quote":"It is written in Java and Scala","point":"Real quote, but from document 1, not 2"},
                  {"doc":9,"quote":"Apache Kafka is a distributed event store","point":"No such document"}]}
                """);

        List<Note> notes = extractor.extract("How do Kafka and RabbitMQ differ?", List.of(KAFKA, PAPER));

        assertThat(notes).extracting(Note::quote).containsExactly(
                "Apache Kafka is a distributed event store and stream-processing platform",
                "RabbitMQ gives lower latency for small messages");
        assertThat(notes.get(0).source()).isEqualTo("wikipedia");
        assertThat(notes.get(0).url()).isEqualTo("https://en.wikipedia.org/wiki/Apache_Kafka");
        assertThat(notes.get(1).url()).isEqualTo("https://arxiv.org/abs/1709.00333");
        assertThat(notes.get(1).subQuestion()).isEqualTo("How do Kafka and RabbitMQ differ?");
    }

    @Test
    void dropsDuplicateQuotesAndNotesWithoutAPoint() {
        var extractor = extractorReplying("""
                {"notes":[
                  {"doc":1,"quote":"It is written in Java and Scala","point":"Language"},
                  {"doc":1,"quote":"It is written in Java and Scala","point":"Language again"},
                  {"doc":1,"quote":"stream-processing platform. It is written","point":""}]}
                """);

        assertThat(extractor.extract("q", List.of(KAFKA))).hasSize(1);
    }

    @Test
    void putsNumberedExcerptsInThePromptAndCutsLongTexts() {
        var model = FakeChatModel.replying("{\"notes\":[]}");
        var longDoc = new SourceDocument("github", "big/repo", "https://github.com/big/repo", "word ".repeat(1000), "1 stars");

        new NoteExtractor(ChatClient.builder(model)).extract("What is it?", List.of(KAFKA, longDoc));

        String user = FakeChatModel.userText(model.prompts().get(0));
        assertThat(user).contains("Research question: What is it?", "[1] (wikipedia) Apache Kafka", "[2] (github) big/repo");
        // the 6000-character text is cut to the first 1500 characters (300 repeats of "word ")
        assertThat(user).contains("word ".repeat(290)).doesNotContain("word ".repeat(310));
    }

    @Test
    void noDocumentsMeansNoAiCall() {
        var model = FakeChatModel.replying("{\"notes\":[]}");

        assertThat(new NoteExtractor(ChatClient.builder(model)).extract("q", List.of())).isEmpty();
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    void aModelThatReturnsNothingGivesNoNotes() {
        assertThat(extractorReplying("{}").extract("q", List.of(KAFKA))).isEmpty();
    }

    @Test
    void aFailedAiCallBecomesAnAiException() {
        var extractor = new NoteExtractor(ChatClient.builder(
                FakeChatModel.failing(new NonTransientAiException("HTTP 401 - invalid_api_key"))));

        assertThatThrownBy(() -> extractor.extract("q", List.of(KAFKA)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("GROQ_API_KEY");
    }
}
