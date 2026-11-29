package com.devisri.citewise.research;

/** Receives short progress messages while a report is made (the web page shows them live). */
@FunctionalInterface
public interface ProgressListener {

    ProgressListener NONE = (stage, message) -> {
    };

    /** @param stage one of planning, searching, reading, writing, verifying */
    void on(String stage, String message);
}
