package com.devisri.citewise.source;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the source clients. Keys come from environment variables only (see application.properties).
 *
 * @param githubToken    optional; raises GitHub's limit from 60 to 5000 calls per hour
 * @param openalexApiKey optional; OpenAlex gives keyless callers a small shared daily budget
 * @param cacheTtl       how long a source response stays cached
 */
@ConfigurationProperties(prefix = "citewise.sources")
public record SourceProperties(String githubToken, String openalexApiKey, Duration cacheTtl) {

    public SourceProperties {
        if (githubToken == null) {
            githubToken = "";
        }
        if (openalexApiKey == null) {
            openalexApiKey = "";
        }
        if (cacheTtl == null) {
            cacheTtl = Duration.ofHours(6);
        }
    }
}
