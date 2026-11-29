package com.devisri.citewise.source;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Production cache (Upstash Redis). If Redis is down the cache acts as empty: a cache problem must
 * slow a report down, never break it.
 */
@Component
@ConditionalOnProperty(name = "citewise.cache.type", havingValue = "redis")
public class RedisSourceCache implements SourceCache {

    private static final Logger log = LoggerFactory.getLogger(RedisSourceCache.class);

    private final StringRedisTemplate redis;

    public RedisSourceCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<String> get(String key) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key));
        } catch (RuntimeException e) {
            log.warn("Redis read failed, treating as cache miss: {}", e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        try {
            redis.opsForValue().set(key, value, ttl);
        } catch (RuntimeException e) {
            log.warn("Redis write failed, response not cached: {}", e.getMessage());
        }
    }
}
