package com.devisri.citewise.source;

/** Fetches the body of one URL as text. Clients depend on this, so tests can feed recorded responses. */
@FunctionalInterface
public interface SourceFetcher {

    String get(String url);
}
