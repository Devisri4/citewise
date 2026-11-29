package com.devisri.citewise.source;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.GZIPInputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The real network call. Every URL is checked against the allowlist first, redirects are never followed,
 * and responses are size-limited. Stack Exchange always sends gzip, so that is unpacked here.
 */
@Component
public class HttpSourceFetcher implements SourceFetcher {

    static final int DEFAULT_MAX_BYTES = 2_000_000;
    private static final String USER_AGENT = "CiteWise/0.1 (portfolio research agent)";

    private final AllowedHosts allowedHosts;
    private final SourceProperties properties;
    private final int maxBytes;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Autowired
    public HttpSourceFetcher(AllowedHosts allowedHosts, SourceProperties properties) {
        this(allowedHosts, properties, DEFAULT_MAX_BYTES);
    }

    HttpSourceFetcher(AllowedHosts allowedHosts, SourceProperties properties, int maxBytes) {
        this.allowedHosts = allowedHosts;
        this.properties = properties;
        this.maxBytes = maxBytes;
    }

    @Override
    public String get(String url) {
        URI uri = allowedHosts.check(url);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, application/atom+xml");
        if ("api.github.com".equals(uri.getHost()) && !properties.githubToken().isBlank()) {
            request.header("Authorization", "Bearer " + properties.githubToken());
        }
        try {
            HttpResponse<InputStream> response = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw new SourceException(uri.getHost() + " answered with status " + response.statusCode());
                }
                boolean gzip = response.headers().firstValue("Content-Encoding").orElse("").equalsIgnoreCase("gzip");
                try (InputStream in = gzip ? new GZIPInputStream(body) : body) {
                    byte[] bytes = in.readNBytes(maxBytes + 1);
                    if (bytes.length > maxBytes) {
                        throw new SourceException(uri.getHost() + " response is larger than " + maxBytes + " bytes");
                    }
                    return new String(bytes, StandardCharsets.UTF_8);
                }
            }
        } catch (IOException e) {
            throw new SourceException("Could not read " + uri.getHost() + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceException("Interrupted while reading " + uri.getHost(), e);
        }
    }
}
