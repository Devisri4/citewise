package com.devisri.citewise.research;

import com.devisri.citewise.source.SourceDocument;
import java.util.List;
import java.util.Map;

/**
 * Everything the researchers found.
 *
 * @param notes     quoted notes with ids N1, N2, ...
 * @param documents the full source texts by URL; the verifier checks quotes against these again
 * @param warnings  things that went wrong but did not stop the report (e.g. a source was down)
 */
public record ResearchResult(List<Note> notes, Map<String, SourceDocument> documents, List<String> warnings) {
}
