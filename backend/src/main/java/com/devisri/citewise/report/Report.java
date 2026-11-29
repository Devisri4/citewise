package com.devisri.citewise.report;

import java.time.Instant;
import java.util.List;

/** The finished report: only claims whose quotes were checked against the real source text. */
public record Report(
        String id,
        String question,
        String title,
        Instant createdAt,
        VerifiedClaim bottomLine,
        List<VerifiedClaim> claims,
        List<Conflict> conflicts,
        List<SourceRef> sources,
        Stats stats,
        List<String> warnings,
        boolean saved) {

    /** A quote shown next to a claim; it was found word-for-word in the source at {@code url}. */
    public record Citation(String noteId, String quote, String source, String title, String url) {
    }

    /** @param confidence HIGH: backed by 2+ kinds of source, MEDIUM: 2+ different pages, LOW: one page */
    public record VerifiedClaim(String text, String confidence, List<Citation> citations) {
    }

    /** Sources that disagree about something; each side is a verified quote. */
    public record Conflict(String description, List<Citation> citations) {
    }

    public record SourceRef(String source, String title, String url) {
    }

    /**
     * @param claimsProposed claims the writer wrote
     * @param claimsVerified claims that survived verification (the rest were dropped)
     * @param verifiedRate   claimsVerified / claimsProposed, 0 to 1
     */
    public record Stats(int claimsProposed, int claimsVerified, double verifiedRate, int notes, int sources) {
    }

    public Report withSaved(boolean value) {
        return new Report(id, question, title, createdAt, bottomLine, claims, conflicts, sources, stats, warnings, value);
    }
}
