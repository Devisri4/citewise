package com.devisri.citewise.source;

/** Thrown when something tries to fetch a URL that is not on the allowlist. */
public class SourceNotAllowedException extends SourceException {

    public SourceNotAllowedException(String message) {
        super(message);
    }
}
