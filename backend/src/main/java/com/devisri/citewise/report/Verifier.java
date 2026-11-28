package com.devisri.citewise.report;

import com.devisri.citewise.report.Report.Citation;
import com.devisri.citewise.report.Report.Conflict;
import com.devisri.citewise.report.Report.SourceRef;
import com.devisri.citewise.report.Report.Stats;
import com.devisri.citewise.report.Report.VerifiedClaim;
import com.devisri.citewise.report.Writer.Claim;
import com.devisri.citewise.report.Writer.ConflictDraft;
import com.devisri.citewise.report.Writer.Draft;
import com.devisri.citewise.research.Note;
import com.devisri.citewise.research.QuoteMatcher;
import com.devisri.citewise.research.ResearchResult;
import com.devisri.citewise.source.SourceDocument;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Stage 4, plain Java (no AI): decides what the reader may see.
 *
 * <p>A claim is kept only if it cites notes that exist and the quote of at least one cited note is found
 * word-for-word in the full text of its source (checked again here, not just when the note was made).
 * Unproven claims are dropped. A "conflict" is kept only if verified quotes from two different pages back it.
 */
@Component
public class Verifier {

    static final int MAX_CLAIMS = 10;

    /** The checked parts of a report. */
    public record Verified(VerifiedClaim bottomLine, List<VerifiedClaim> claims, List<Conflict> conflicts,
                           List<SourceRef> sources, Stats stats) {
    }

    public Verified verify(Draft draft, ResearchResult research) {
        Map<String, Note> notesById = new LinkedHashMap<>();
        research.notes().forEach(n -> notesById.put(n.id(), n));
        Map<String, SourceDocument> documents = research.documents();

        int proposed = 0;
        VerifiedClaim bottomLine = null;
        if (draft != null && draft.bottomLine() != null) {
            proposed++;
            bottomLine = checkClaim(draft.bottomLine(), notesById, documents);
        }

        List<VerifiedClaim> claims = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (draft != null && draft.claims() != null) {
            int considered = 0;
            for (Claim c : draft.claims()) {
                if (c == null || c.text() == null || considered >= MAX_CLAIMS) {
                    continue;
                }
                considered++;
                proposed++;
                VerifiedClaim checked = checkClaim(c, notesById, documents);
                if (checked != null && seen.add(checked.text().toLowerCase(Locale.ROOT))) {
                    claims.add(checked);
                }
            }
        }

        List<Conflict> conflicts = new ArrayList<>();
        if (draft != null && draft.conflicts() != null) {
            for (ConflictDraft c : draft.conflicts()) {
                Conflict checked = checkConflict(c, notesById, documents);
                if (checked != null) {
                    conflicts.add(checked);
                }
            }
        }

        int verified = (bottomLine == null ? 0 : 1) + claims.size();
        List<SourceRef> sources = sourcesOf(bottomLine, claims, conflicts);
        double rate = proposed == 0 ? 0 : (double) verified / proposed;
        return new Verified(bottomLine, List.copyOf(claims), List.copyOf(conflicts), sources,
                new Stats(proposed, verified, Math.round(rate * 1000) / 1000.0, research.notes().size(), sources.size()));
    }

    private VerifiedClaim checkClaim(Claim claim, Map<String, Note> notesById, Map<String, SourceDocument> documents) {
        String text = claim.text() == null ? "" : claim.text().strip();
        if (text.length() < 15 || text.length() > 400) {
            return null;
        }
        List<Citation> citations = provenCitations(claim.noteIds(), notesById, documents);
        if (citations.isEmpty()) {
            return null;
        }
        return new VerifiedClaim(text, confidence(citations), citations);
    }

    private Conflict checkConflict(ConflictDraft draft, Map<String, Note> notesById, Map<String, SourceDocument> documents) {
        if (draft == null || draft.description() == null) {
            return null;
        }
        String description = draft.description().strip();
        if (description.length() < 10 || description.length() > 300) {
            return null;
        }
        List<Citation> citations = provenCitations(draft.noteIds(), notesById, documents);
        long pages = citations.stream().map(Citation::url).distinct().count();
        return pages >= 2 ? new Conflict(description, citations) : null;
    }

    /** The cited notes that exist and whose quote is really in their source text. */
    private List<Citation> provenCitations(List<String> noteIds, Map<String, Note> notesById,
                                           Map<String, SourceDocument> documents) {
        List<Citation> citations = new ArrayList<>();
        if (noteIds == null) {
            return citations;
        }
        Set<String> used = new HashSet<>();
        for (String id : noteIds) {
            Note note = id == null ? null : notesById.get(id.strip().toUpperCase(Locale.ROOT));
            if (note == null || !used.add(note.id())) {
                continue;
            }
            SourceDocument doc = documents.get(note.url());
            if (doc != null && QuoteMatcher.appearsIn(note.quote(), doc.text())) {
                citations.add(new Citation(note.id(), note.quote(), note.source(), note.title(), note.url()));
            }
        }
        return citations;
    }

    static String confidence(List<Citation> citations) {
        if (citations.stream().map(Citation::source).distinct().count() >= 2) {
            return "HIGH";
        }
        return citations.stream().map(Citation::url).distinct().count() >= 2 ? "MEDIUM" : "LOW";
    }

    private static List<SourceRef> sourcesOf(VerifiedClaim bottomLine, List<VerifiedClaim> claims, List<Conflict> conflicts) {
        Map<String, SourceRef> byUrl = new LinkedHashMap<>();
        List<Citation> all = new ArrayList<>();
        if (bottomLine != null) {
            all.addAll(bottomLine.citations());
        }
        claims.forEach(c -> all.addAll(c.citations()));
        conflicts.forEach(c -> all.addAll(c.citations()));
        all.forEach(c -> byUrl.putIfAbsent(c.url(), new SourceRef(c.source(), c.title(), c.url())));
        return List.copyOf(byUrl.values());
    }
}
