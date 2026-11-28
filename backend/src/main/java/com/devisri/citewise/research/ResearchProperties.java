package com.devisri.citewise.research;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits for the researchers (see application.properties).
 *
 * @param maxDocsPerQuestion documents read per sub-question
 * @param resultsPerSource   results asked from each source
 * @param aiConcurrency      AI calls allowed at the same time (the free tier limits tokens per minute)
 */
@ConfigurationProperties(prefix = "citewise.research")
public record ResearchProperties(int maxDocsPerQuestion, int resultsPerSource, int aiConcurrency) {

    public ResearchProperties {
        maxDocsPerQuestion = maxDocsPerQuestion <= 0 ? 6 : maxDocsPerQuestion;
        resultsPerSource = resultsPerSource <= 0 ? 3 : resultsPerSource;
        aiConcurrency = aiConcurrency <= 0 ? 2 : aiConcurrency;
    }
}
