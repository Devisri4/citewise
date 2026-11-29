package com.devisri.citewise.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** Runs against a real Redis. GitHub CI has Docker; on this laptop (no Docker) the test is skipped. */
@Testcontainers(disabledWithoutDocker = true)
class RedisSourceCacheContainerTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Test
    void storesAndExpiresEntriesInRealRedis() throws Exception {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        factory.afterPropertiesSet();
        var template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        var cache = new RedisSourceCache(template);

        assertThat(cache.get("missing")).isEmpty();
        cache.put("k", "value", Duration.ofSeconds(1));
        assertThat(cache.get("k")).contains("value");

        Thread.sleep(1500);
        assertThat(cache.get("k")).isEmpty();
        factory.destroy();
    }
}
