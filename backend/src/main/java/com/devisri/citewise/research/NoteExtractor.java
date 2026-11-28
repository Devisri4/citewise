package com.devisri.citewise.research;

import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.source.SourceDocument;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Reads a few source texts for one sub-question and pulls out quoted notes (one AI call).
 * The AI only proposes quotes; every quote is then checked in Java against the full source text,
 * and quotes that are not really there are dropped.
 */
@Service
public class NoteExtractor {

    static final int MAX_NOTES = 6;
    /** Only the start of each text goes into the prompt, to stay inside the free tokens-per-minute limit. */
    static final int PROMPT_CHARS = 1500;

    static final String SYSTEM_PROMPT = """
            You read numbered source excerpts and pull out short quotes that help answer a research question.

            For each note give:
            - doc: the number of the excerpt the quote came from
            - quote: copied EXACTLY, word for word, from that one excerpt (20 to 300 characters). Never paraphrase,
              never fix typos, never join sentences from different places.
            - point: one short sentence saying what the quote tells us about the question

            Return at most 6 notes. Skip excerpts that are not relevant. If nothing is relevant return no notes.
            """;

    /** What the AI returns. */
    public record Extraction(List<RawNote> notes) {
    }

    public record RawNote(int doc, String quote, String point) {
    }

    private final ChatClient chat;

    public NoteExtractor(ChatClient.Builder chatBuilder) {
        this.chat = chatBuilder.build();
    }

    /** Returns only notes whose quote is really in the cited document. */
    public List<Note> extract(String subQuestion, List<SourceDocument> documents) {
        if (documents.isEmpty()) {
            return List.of();
        }
        Extraction raw;
        try {
            raw = chat.prompt().system(SYSTEM_PROMPT).user(userMessage(subQuestion, documents)).call().entity(Extraction.class);
        } catch (RuntimeException e) {
            throw AiException.from(e, "The AI could not read the sources. Please try again.");
        }
        return verified(raw, subQuestion, documents);
    }

    static String userMessage(String subQuestion, List<SourceDocument> documents) {
        StringBuilder sb = new StringBuilder("Research question: ").append(subQuestion).append("\n");
        for (int i = 0; i < documents.size(); i++) {
            SourceDocument d = documents.get(i);
            String text = d.text().length() <= PROMPT_CHARS ? d.text() : d.text().substring(0, PROMPT_CHARS);
            sb.append("\n[").append(i + 1).append("] (").append(d.source()).append(") ").append(d.title()).append('\n')
                    .append(text).append('\n');
        }
        return sb.toString();
    }

    /** The "no invented quotes" rule: keep a note only if its quote appears in the document it cites. */
    static List<Note> verified(Extraction raw, String subQuestion, List<SourceDocument> documents) {
        List<Note> notes = new ArrayList<>();
        if (raw == null || raw.notes() == null) {
            return notes;
        }
        Set<String> seenQuotes = new HashSet<>();
        for (RawNote r : raw.notes()) {
            if (r == null || notes.size() >= MAX_NOTES || r.doc() < 1 || r.doc() > documents.size()) {
                continue;
            }
            SourceDocument doc = documents.get(r.doc() - 1);
            if (!QuoteMatcher.appearsIn(r.quote(), doc.text())) {
                continue;
            }
            String quote = r.quote().strip();
            String point = r.point() == null ? "" : r.point().strip();
            if (point.isEmpty() || !seenQuotes.add(doc.url() + "|" + quote)) {
                continue;
            }
            notes.add(new Note(null, subQuestion, doc.source(), doc.title(), doc.url(), quote,
                    point.length() > 300 ? point.substring(0, 300) : point));
        }
        return notes;
    }
}
