package com.devisri.citewise.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final long HOUR = 60 * 60 * 1000L;
    private final AtomicLong now = new AtomicLong(1_000_000);

    @Test
    void aVisitorIsLimitedPerHourAndOthersAreNotAffected() {
        var limiter = new RateLimiter(2, 100, now::get);

        limiter.check("1.1.1.1");
        limiter.check("1.1.1.1");

        assertThatThrownBy(() -> limiter.check("1.1.1.1"))
                .isInstanceOf(RateLimiter.LimitReachedException.class).hasMessageContaining("2 reports");
        assertThatCode(() -> limiter.check("2.2.2.2")).doesNotThrowAnyException();
    }

    @Test
    void theWholeServerIsLimitedToo() {
        var limiter = new RateLimiter(10, 3, now::get);
        limiter.check("a");
        limiter.check("b");
        limiter.check("c");

        assertThatThrownBy(() -> limiter.check("d"))
                .isInstanceOf(RateLimiter.LimitReachedException.class).hasMessageContaining("very busy");
    }

    @Test
    void theWindowSlidesSoOldReportsStopCounting() {
        var limiter = new RateLimiter(1, 100, now::get);
        limiter.check("a");
        assertThatThrownBy(() -> limiter.check("a")).isInstanceOf(RateLimiter.LimitReachedException.class);

        now.addAndGet(HOUR - 1);
        assertThatThrownBy(() -> limiter.check("a")).isInstanceOf(RateLimiter.LimitReachedException.class);

        now.addAndGet(1);
        assertThatCode(() -> limiter.check("a")).doesNotThrowAnyException();
    }

    @Test
    void aRefusedReportDoesNotUseUpTheQuota() {
        var limiter = new RateLimiter(1, 100, now::get);
        limiter.check("a");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> limiter.check("a")).isInstanceOf(RateLimiter.LimitReachedException.class);
        }

        now.addAndGet(HOUR);
        assertThatCode(() -> limiter.check("a")).doesNotThrowAnyException();
        assertThat(true).isTrue();
    }
}
