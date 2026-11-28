package com.devisri.citewise.research;

/**
 * One quoted fact from one source. The quote was checked to appear word-for-word in that source's text.
 *
 * @param id          "N1", "N2", ... (assigned once all researchers are done)
 * @param subQuestion the sub-question this note helps answer
 * @param source      source name, e.g. "arxiv"
 * @param title       title of the source page or paper
 * @param url         link to the source (also the key used to find its full text again)
 * @param quote       exact words from the source
 * @param point       one sentence on what the quote tells us
 */
public record Note(String id, String subQuestion, String source, String title, String url, String quote, String point) {

    public Note withId(String newId) {
        return new Note(newId, subQuestion, source, title, url, quote, point);
    }
}
