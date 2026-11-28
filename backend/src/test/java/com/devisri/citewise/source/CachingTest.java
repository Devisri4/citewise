package com.devisri.citewise.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class CachingTest {

    /** A clock the test can move forward. */
    private static class MovableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final SourceProperties props = new SourceProperties("", "", Duration.ofHours(1));

    /** HttpSourceFetcher is a class, so wrap a counting lambda in a subclass-free adapter via the real type. */
    private static class CountingFetcher extends HttpSourceFetcher {
        final AtomicInteger calls = new AtomicInteger();
        String answer = "body";
        boolean fail;

        CountingFetcher() {
            super(new AllowedHosts(), new SourceProperties("", "", null));
        }

        @Override
        public String get(String url) {
            calls.incrementAndGet();
            if (fail) {
                throw new SourceException("down");
            }
            return answer + ":" + url;
        }
    }

    @Test
    void secondCallForTheSameUrlComesFromTheCache() {
        var net = new CountingFetcher();
        var fetcher = new CachingFetcher(net, new InMemorySourceCache(), props);

        String first = fetcher.get("https://api.github.com/a");
        String second = fetcher.get("https://api.github.com/a");

        assertThat(second).isEqualTo(first);
        assertThat(net.calls).hasValue(1);
    }

    @Test
    void differentUrlsAreCachedSeparately() {
        var net = new CountingFetcher();
        var fetcher = new CachingFetcher(net, new InMemorySourceCache(), props);

        assertThat(fetcher.get("https://api.github.com/a")).isNotEqualTo(fetcher.get("https://api.github.com/b"));
        assertThat(net.calls).hasValue(2);
    }

    @Test
    void failuresAreNotCached() {
        var net = new CountingFetcher();
        var fetcher = new CachingFetcher(net, new InMemorySourceCache(), props);

        net.fail = true;
        assertThatThrownBy(() -> fetcher.get("https://api.github.com/a")).isInstanceOf(SourceException.class);
        net.fail = false;

        assertThat(fetcher.get("https://api.github.com/a")).isEqualTo("body:https://api.github.com/a");
        assertThat(net.calls).hasValue(2);
    }

    @Test
    void entriesExpireAfterTheirTtl() {
        var clock = new MovableClock();
        var cache = new InMemorySourceCache(clock);
        cache.put("k", "v", Duration.ofMinutes(10));

        clock.now = clock.now.plus(Duration.ofMinutes(9));
        assertThat(cache.get("k")).contains("v");

        clock.now = clock.now.plus(Duration.ofMinutes(2));
        assertThat(cache.get("k")).isEmpty();
    }

    @Test
    void inMemoryCacheStaysBounded() {
        var cache = new InMemorySourceCache();
        for (int i = 0; i < 1500; i++) {
            cache.put("k" + i, "v", Duration.ofHours(1));
        }

        assertThat(cache.get("k1499")).contains("v");
        assertThat(cache.get("k0")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisCacheTreatsRedisFailuresAsMissesInsteadOfBreakingTheReport() {
        var redis = mock(StringRedisTemplate.class);
        var ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenThrow(new IllegalStateException("connection refused"));
        org.mockito.Mockito.doThrow(new IllegalStateException("connection refused"))
                .when(ops).set(anyString(), anyString(), any(Duration.class));
        var cache = new RedisSourceCache(redis);

        assertThat(cache.get("k")).isEmpty();
        cache.put("k", "v", Duration.ofMinutes(1)); // must not throw
    }
}
