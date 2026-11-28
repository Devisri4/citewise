package com.devisri.citewise.research;

/**
 * The proof step: is this quote really in the source text? Plain string matching in Java, not an AI opinion.
 *
 * <p>Only differences that carry no meaning are ignored: runs of whitespace, curly versus straight quotes and
 * dashes, and "..." at the very start or end of a quote. Words, spelling, numbers and letter case must match.
 */
public final class QuoteMatcher {

    public static final int MIN_QUOTE_CHARS = 20;
    public static final int MAX_QUOTE_CHARS = 400;

    private QuoteMatcher() {
    }

    /** True if {@code quote} (a sensible length) appears in {@code sourceText}. */
    public static boolean appearsIn(String quote, String sourceText) {
        if (quote == null || sourceText == null) {
            return false;
        }
        String q = trimEllipsis(normalize(quote));
        if (q.length() < MIN_QUOTE_CHARS || q.length() > MAX_QUOTE_CHARS) {
            return false;
        }
        return normalize(sourceText).contains(q);
    }

    static String normalize(String s) {
        String t = s.replace('‘', '\'').replace('’', '\'')
                .replace('“', '"').replace('”', '"')
                .replace('–', '-').replace('—', '-')
                .replace(' ', ' ');
        return t.replaceAll("\\s+", " ").strip();
    }

    private static String trimEllipsis(String s) {
        String t = s;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String dots : new String[] {"...", "…"}) {
                if (t.startsWith(dots)) {
                    t = t.substring(dots.length()).strip();
                    changed = true;
                }
                if (t.endsWith(dots)) {
                    t = t.substring(0, t.length() - dots.length()).strip();
                    changed = true;
                }
            }
        }
        return t;
    }
}
