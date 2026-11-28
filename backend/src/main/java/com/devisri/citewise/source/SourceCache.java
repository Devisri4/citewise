package com.devisri.citewise.source;

import java.time.Duration;
import java.util.Optional;

/** Stores source responses so the same question does not use up the free API limits twice. */
public interface SourceCache {

    Optional<String> get(String key);

    void put(String key, String value, Duration ttl);
}
