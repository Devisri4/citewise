package com.devisri.citewise.source;

/** A source could not be read (bad status, too large, network problem, unreadable response). */
public class SourceException extends RuntimeException {

    public SourceException(String message) {
        super(message);
    }

    public SourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
