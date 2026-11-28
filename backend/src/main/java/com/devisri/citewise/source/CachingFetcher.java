package com.devisri.citewise.source;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** Wraps the real fetcher: a cached URL is answered without touching the network. Failures are never cached. */
@Component
@Primary
public class CachingFetcher implements SourceFetcher {

    private final SourceFetcher delegate;
    private final SourceCache cache;
    private final SourceProperties properties;

    public CachingFetcher(HttpSourceFetcher delegate, SourceCache cache, SourceProperties properties) {
        this.delegate = delegate;
        this.cache = cache;
        this.properties = properties;
    }

    @Override
    public String get(String url) {
        String key = "citewise:src:" + sha256(url);
        Optional<String> cached = cache.get(key);
        if (cached.isPresent()) {
            return cached.get();
        }
        String body = delegate.get(url);
        cache.put(key, body, properties.cacheTtl());
        return body;
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
