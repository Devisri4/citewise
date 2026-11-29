package com.devisri.citewise.report;

import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.research.Note;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Stage 3: one AI call writes the report from the notes only; every claim must name the notes it rests on.
 * Its output is a draft: nothing in it is trusted until the {@link Verifier} has checked it.
 */
@Service
public class Writer {

    /** Notes sent to the writer; keeps the prompt small for the free tokens-per-minute limit. */
    static final int MAX_NOTES = 30;

    static final String SYSTEM_PROMPT = """
            You write short research reports. You get a question and numbered notes. Each note has an id (N1, N2, ...),
            a source, a point and a quote.

            Rules:
            - Use ONLY the notes. Never add facts, numbers, names or dates that are not in the notes.
            - bottomLine: one sentence that directly answers the question, with the noteIds it rests on.
            - claims: 4 to 8 claims, one sentence each. Every claim lists the noteIds that support it (1 to 3 ids).
              Prefer claims supported by notes from different sources.
            - conflicts: only where notes from different sources disagree. Give a short description and the noteIds
              (at least 2) of the disagreeing notes. Use an empty list if nothing conflicts.
            - If the notes cannot answer the question, write fewer claims. Do not guess.
            """;

    /** What the AI returns. */
    public record Draft(Claim bottomLine, List<Claim> claims, List<ConflictDraft> conflicts) {
    }

    public record Claim(String text, List<String> noteIds) {
    }

    public record ConflictDraft(String description, List<String> noteIds) {
    }

    private final ChatClient chat;

    public Writer(ChatClient.Builder chatBuilder) {
        this.chat = chatBuilder.build();
    }

    public Draft write(String question, List<Note> notes) {
        try {
            return chat.prompt().system(SYSTEM_PROMPT).user(userMessage(question, select(notes))).call().entity(Draft.class);
        } catch (RuntimeException e) {
            throw AiException.from(e, "The AI could not write the report. Please try again.");
        }
    }

    static String userMessage(String question, List<Note> notes) {
        StringBuilder sb = new StringBuilder("Question: ").append(question).append("\n\nNotes:\n");
        for (Note n : notes) {
            sb.append(n.id()).append(" [").append(n.source()).append("] point: ").append(n.point())
                    .append(" | quote: \"").append(n.quote()).append("\"\n");
        }
        return sb.toString();
    }

    /** At most {@link #MAX_NOTES} notes, taken in turn from each sub-question so none is left out. */
    static List<Note> select(List<Note> notes) {
        if (notes.size() <= MAX_NOTES) {
            return notes;
        }
        Map<String, List<Note>> bySubQuestion = new LinkedHashMap<>();
        notes.forEach(n -> bySubQuestion.computeIfAbsent(n.subQuestion(), k -> new ArrayList<>()).add(n));
        List<Note> chosen = new ArrayList<>();
        for (int round = 0; chosen.size() < MAX_NOTES; round++) {
            boolean any = false;
            for (List<Note> group : bySubQuestion.values()) {
                if (round < group.size() && chosen.size() < MAX_NOTES) {
                    chosen.add(group.get(round));
                    any = true;
                }
            }
            if (!any) {
                break;
            }
        }
        return chosen;
    }
}
