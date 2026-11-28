package com.devisri.citewise.source;

/**
 * One piece of source text found by a {@link Source}. The writer may only quote from {@code text},
 * and the verifier later checks every quote against exactly this text.
 *
 * @param source name of the source, e.g. "arxiv"
 * @param title  title of the page, paper, post or repository
 * @param url    link a reader can open to check the source
 * @param text   the readable text (clipped to a safe length)
 * @param detail short extra info such as "cited by 74" or "1200 stars"; may be empty
 */
public record SourceDocument(String source, String title, String url, String text, String detail) {
}
