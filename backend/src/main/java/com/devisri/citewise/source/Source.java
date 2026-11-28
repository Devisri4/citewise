package com.devisri.citewise.source;

import java.util.List;

/** A free, allowlisted place to search for evidence. */
public interface Source {

    /** Short stable name, e.g. "wikipedia". */
    String name();

    /** Searches and returns up to {@code limit} documents that have readable text. */
    List<SourceDocument> search(String query, int limit);
}
