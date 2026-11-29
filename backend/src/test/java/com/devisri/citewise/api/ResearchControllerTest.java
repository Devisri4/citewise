package com.devisri.citewise.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.report.Report;
import com.devisri.citewise.report.ResearchException;
import com.devisri.citewise.report.ResearchService;
import com.devisri.citewise.research.ProgressListener;
import com.devisri.citewise.store.ReportStore;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "citewise.limits.reports-per-visitor-per-hour=3")
class ResearchControllerTest {

    private static final String QUESTION = "Kafka vs RabbitMQ for event-driven systems?";

    @Autowired
    MockMvc mvc;

    @Autowired
    ReportStore store;

    @MockitoBean
    ResearchService service;

    private static Report report(String id) {
        var citation = new Report.Citation("N1", "a quote that is long enough", "wikipedia", "Apache Kafka", "https://en.wikipedia.org/wiki/Apache_Kafka");
        var claim = new Report.VerifiedClaim("Kafka is a log.", "LOW", List.of(citation));
        return new Report(id, QUESTION, "Kafka or RabbitMQ", Instant.parse("2026-01-01T00:00:00Z"), claim, List.of(claim), List.of(),
                List.of(new Report.SourceRef("wikipedia", "Apache Kafka", citation.url())),
                new Report.Stats(2, 2, 1.0, 1, 1), List.of(), true);
    }

    private static String body(String question) {
        return "{\"question\":\"" + question + "\"}";
    }

    @Test
    void postReturnsTheReportAsJson() throws Exception {
        when(service.research(anyString(), any())).thenReturn(report("abcdefghijkl"));

        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.1").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("abcdefghijkl"))
                .andExpect(jsonPath("$.bottomLine.text").value("Kafka is a log."))
                .andExpect(jsonPath("$.claims[0].citations[0].url").value("https://en.wikipedia.org/wiki/Apache_Kafka"))
                .andExpect(jsonPath("$.stats.verifiedRate").value(1.0))
                .andExpect(jsonPath("$.createdAt").value("2026-01-01T00:00:00Z"));
    }

    @Test
    void invalidQuestionsAreRejectedBeforeAnyWork() throws Exception {
        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.2").contentType(MediaType.APPLICATION_JSON).content(body("short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("question must be between 10 and 500 characters"));
        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.2").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.2").contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Request body must be JSON with a question."));
    }

    @Test
    void failuresBecomeClearErrorsWithFittingStatuses() throws Exception {
        when(service.research(anyString(), any()))
                .thenThrow(new ResearchException("No usable evidence was found for this question. Try rephrasing it."))
                .thenThrow(new AiException("The AI service is busy.", true, null))
                .thenThrow(new AiException("The server's AI key was rejected.", false, null));

        for (int expected : new int[] {400, 429, 503}) {
            mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.3").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                    .andExpect(status().is(expected))
                    .andExpect(jsonPath("$.error").isNotEmpty());
        }
    }

    @Test
    void aVisitorOverTheLimitGetsA429() throws Exception {
        when(service.research(anyString(), any())).thenReturn(report("abcdefghijkl"));

        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.4").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.4").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("3 reports")));
        // a different visitor is not affected
        mvc.perform(post("/api/research").header("X-Forwarded-For", "10.0.0.5").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                .andExpect(status().isOk());
    }

    @Test
    void theLimiterTrustsOnlyTheLastForwardedAddress() throws Exception {
        when(service.research(anyString(), any())).thenReturn(report("abcdefghijkl"));

        // the visitor invents different first addresses, but the proxy-added last one is always the same
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/research").header("X-Forwarded-For", "6.6.6." + i + ", 10.0.0.6").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/research").header("X-Forwarded-For", "6.6.6.99, 10.0.0.6").contentType(MediaType.APPLICATION_JSON).content(body(QUESTION)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void aSavedReportCanBeOpenedByItsId() throws Exception {
        var saved = report("AbCd_fGh-JkL");
        assertThat(store.save(saved)).isTrue();

        mvc.perform(get("/api/reports/AbCd_fGh-JkL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Kafka or RabbitMQ"))
                .andExpect(jsonPath("$.claims[0].citations[0].quote").value("a quote that is long enough"))
                .andExpect(jsonPath("$.saved").value(true));
    }

    @Test
    void unknownOrMalformedReportIdsAreA404() throws Exception {
        mvc.perform(get("/api/reports/doesnotexist")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("not found")));
        mvc.perform(get("/api/reports/AAAAAAAAAAAA")).andExpect(status().isNotFound());
        mvc.perform(get("/api/reports/..%2F..%2Fetc")).andExpect(status().is4xxClientError());
    }

    @Test
    void theStreamSendsProgressThenTheReport() throws Exception {
        when(service.research(anyString(), any())).thenAnswer(inv -> {
            ProgressListener listener = inv.getArgument(1);
            listener.on("planning", "Planning the research...");
            listener.on("searching", "Searching wikipedia");
            return report("abcdefghijkl");
        });

        MvcResult result = mvc.perform(get("/api/research/stream").param("question", QUESTION).header("X-Forwarded-For", "10.0.0.7"))
                .andExpect(request().asyncStarted()).andReturn();

        await().atMost(java.time.Duration.ofSeconds(5)).until(() -> result.getResponse().getContentAsString().contains("event:report"));
        String sse = result.getResponse().getContentAsString();
        assertThat(sse).contains("event:progress", "\"stage\":\"planning\"", "Searching wikipedia", "\"id\":\"abcdefghijkl\"");
        assertThat(sse.indexOf("event:progress")).isLessThan(sse.indexOf("event:report"));
    }

    @Test
    void streamProblemsArriveAsAFailureEventBecauseBrowsersCannotReadHttpErrors() throws Exception {
        when(service.research(anyString(), any())).thenThrow(new ResearchException("No usable evidence was found for this question. Try rephrasing it."));

        MvcResult result = mvc.perform(get("/api/research/stream").param("question", QUESTION).header("X-Forwarded-For", "10.0.0.8"))
                .andExpect(request().asyncStarted()).andReturn();

        await().atMost(java.time.Duration.ofSeconds(5)).until(() -> result.getResponse().getContentAsString().contains("event:failure"));
        assertThat(result.getResponse().getContentAsString()).contains("No usable evidence", "event:failure").doesNotContain("event:report");
    }

    @Test
    void unexpectedErrorsInTheStreamDoNotLeakInternals() throws Exception {
        when(service.research(anyString(), any())).thenThrow(new IllegalStateException("db password is hunter2"));

        MvcResult result = mvc.perform(get("/api/research/stream").param("question", QUESTION).header("X-Forwarded-For", "10.0.0.9"))
                .andExpect(request().asyncStarted()).andReturn();

        await().atMost(java.time.Duration.ofSeconds(5)).until(() -> result.getResponse().getContentAsString().contains("event:failure"));
        assertThat(result.getResponse().getContentAsString()).contains("Something went wrong").doesNotContain("hunter2");
    }
}
