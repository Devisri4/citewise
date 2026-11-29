package com.devisri.citewise.report;

/** The question could not be turned into a report (bad input, or the sources had nothing usable). Safe to show. */
public class ResearchException extends RuntimeException {

    public ResearchException(String message) {
        super(message);
    }
}
