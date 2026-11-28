package com.devisri.citewise.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devisri.citewise.FakeChatModel;
import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.report.Writer.Draft;
import com.devisri.citewise.research.Note;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.TransientAiException;

class WriterTest {

    private static Note note(int i, String subQuestion) {
        return new Note("N" + i, subQuestion, "wikipedia", "T", "https://x.org/" + i, "quote number " + i + " is long enough", "point " + i);
    }

    @Test
    void sendsOnlyNotesAndTheQuestionAndParsesTheDraft() {
        var model = FakeChatModel.replying("""
                {"bottomLine":{"text":"Kafka is a log.","noteIds":["N1"]},
                 "claims":[{"text":"It stores events.","noteIds":["N1","N2"]}],
                 "conflicts":[{"description":"They disagree.","noteIds":["N1","N2"]}]}""");

        Draft draft = new Writer(ChatClient.builder(model)).write("What is Kafka?", List.of(note(1, "a"), note(2, "a")));

        assertThat(draft.bottomLine().noteIds()).containsExactly("N1");
        assertThat(draft.claims().get(0).noteIds()).containsExactly("N1", "N2");
        assertThat(draft.conflicts().get(0).description()).isEqualTo("They disagree.");
        var prompt = model.prompts().get(0);
        assertThat(FakeChatModel.systemText(prompt)).contains("Use ONLY the notes");
        assertThat(FakeChatModel.userText(prompt)).contains("Question: What is Kafka?",
                "N1 [wikipedia] point: point 1 | quote: \"quote number 1 is long enough\"", "N2 [wikipedia]");
    }

    @Test
    void sendsAtMostThirtyNotesTakenFairlyFromEverySubQuestion() {
        List<Note> notes = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            notes.add(note(i, "sub-A"));         // sub-question A has 40 notes ...
        }
        notes.add(note(41, "sub-B"));            // ... and B has only one, which must not be crowded out
        notes.add(note(42, "sub-C"));

        List<Note> selected = Writer.select(notes);

        assertThat(selected).hasSize(Writer.MAX_NOTES);
        assertThat(selected).extracting(Note::id).contains("N41", "N42", "N1");
        assertThat(Writer.select(notes.subList(0, 5))).hasSize(5);
    }

    @Test
    void aFailedAiCallBecomesAnAiException() {
        var writer = new Writer(ChatClient.builder(FakeChatModel.failing(new TransientAiException("HTTP 429"))));

        assertThatThrownBy(() -> writer.write("q", List.of(note(1, "a")))).isInstanceOf(AiException.class);
    }
}
