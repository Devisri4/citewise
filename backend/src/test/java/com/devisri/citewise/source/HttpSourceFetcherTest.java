package com.devisri.citewise.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Talks to a small local test server, so the real HTTP code runs without touching the internet. */
class HttpSourceFetcherTest {

    private HttpServer server;
    private String base;
    private final AtomicReference<String> lastAuthHeader = new AtomicReference<>();

    private HttpSourceFetcher fetcher(int maxBytes) {
        // the local server is plain http on localhost, so this test-only allowlist permits both
        return new HttpSourceFetcher(new AllowedHosts(Set.of("localhost"), false),
                new SourceProperties("", "", null), maxBytes);
    }

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/ok", ex -> reply(ex, 200, "hello", false));
        server.createContext("/gzip", ex -> reply(ex, 200, "{\"zipped\":true}", true));
        server.createContext("/big", ex -> reply(ex, 200, "x".repeat(5000), false));
        server.createContext("/boom", ex -> reply(ex, 500, "oops", false));
        server.createContext("/redirect", ex -> {
            ex.getResponseHeaders().add("Location", "http://169.254.169.254/latest/meta-data/");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/auth", ex -> {
            lastAuthHeader.set(ex.getRequestHeaders().getFirst("Authorization"));
            reply(ex, 200, "ok", false);
        });
        server.start();
        base = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void returnsTheBody() {
        assertThat(fetcher(1000).get(base + "/ok")).isEqualTo("hello");
    }

    @Test
    void unpacksGzipResponsesLikeStackExchangeSends() {
        assertThat(fetcher(1000).get(base + "/gzip")).isEqualTo("{\"zipped\":true}");
    }

    @Test
    void rejectsResponsesLargerThanTheLimit() {
        assertThatThrownBy(() -> fetcher(1000).get(base + "/big"))
                .isInstanceOf(SourceException.class).hasMessageContaining("larger than 1000");
    }

    @Test
    void badStatusBecomesASourceException() {
        assertThatThrownBy(() -> fetcher(1000).get(base + "/boom"))
                .isInstanceOf(SourceException.class).hasMessageContaining("status 500");
    }

    @Test
    void neverFollowsRedirects() {
        assertThatThrownBy(() -> fetcher(1000).get(base + "/redirect"))
                .isInstanceOf(SourceException.class).hasMessageContaining("status 302");
    }

    @Test
    void doesNotSendTheGitHubTokenToOtherHosts() {
        var withToken = new HttpSourceFetcher(new AllowedHosts(Set.of("localhost"), false),
                new SourceProperties("secret-token", "", null), 1000);

        withToken.get(base + "/auth");

        assertThat(lastAuthHeader.get()).isNull();
    }

    @Test
    void refusesDisallowedHostsBeforeAnyNetworkCall() {
        var real = new HttpSourceFetcher(new AllowedHosts(), new SourceProperties("", "", null));

        assertThatThrownBy(() -> real.get(base + "/ok")).isInstanceOf(SourceNotAllowedException.class);
        assertThatThrownBy(() -> real.get("https://evil.example/")).isInstanceOf(SourceNotAllowedException.class);
    }

    private static void reply(com.sun.net.httpserver.HttpExchange ex, int status, String body, boolean gzip)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (gzip) {
            var out = new ByteArrayOutputStream();
            try (var gz = new GZIPOutputStream(out)) {
                gz.write(bytes);
            }
            bytes = out.toByteArray();
            ex.getResponseHeaders().add("Content-Encoding", "gzip");
        }
        ex.sendResponseHeaders(status, bytes.length);
        try (var os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
