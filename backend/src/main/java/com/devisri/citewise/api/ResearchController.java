package com.devisri.citewise.api;

import com.devisri.citewise.ai.AiException;
import com.devisri.citewise.report.Report;
import com.devisri.citewise.report.ResearchException;
import com.devisri.citewise.report.ResearchService;
import com.devisri.citewise.research.ProgressListener;
import com.devisri.citewise.store.ReportStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
public class ResearchController {

    private static final Logger log = LoggerFactory.getLogger(ResearchController.class);

    public record ResearchRequest(
            @NotBlank(message = "question is required")
            @Size(min = ResearchService.MIN_QUESTION, max = ResearchService.MAX_QUESTION,
                    message = "question must be between 10 and 500 characters") String question) {
    }

    /** Thrown inside the progress listener when the browser has gone away, to stop the work. */
    private static class ClientGoneException extends RuntimeException {
        ClientGoneException(Throwable cause) {
            super("The client disconnected", cause);
        }
    }

    private final ResearchService service;
    private final ReportStore store;
    private final RateLimiter limiter;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public ResearchController(ResearchService service, ReportStore store, RateLimiter limiter) {
        this.service = service;
        this.store = store;
        this.limiter = limiter;
    }

    /** Makes a report and answers when it is done (no live progress). */
    @PostMapping("/research")
    public Report research(@Valid @RequestBody ResearchRequest request, HttpServletRequest http) {
        limiter.check(visitor(http));
        return service.research(request.question(), ProgressListener.NONE);
    }

    /**
     * Makes a report and streams progress as Server-Sent Events: "progress" {stage, message} while it works,
     * then one "report" event (the full report) or one "failure" {error} event. The browser's EventSource can
     * only read events, not HTTP errors, so every problem is sent as a "failure" event.
     */
    @GetMapping(value = "/research/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String question, HttpServletRequest http) {
        SseEmitter emitter = new SseEmitter(5 * 60 * 1000L);
        String visitor = visitor(http);
        executor.submit(() -> {
            try {
                limiter.check(visitor);
                Report report = service.research(question, (stage, message) ->
                        send(emitter, "progress", Map.of("stage", stage, "message", message)));
                send(emitter, "report", report);
                emitter.complete();
            } catch (ClientGoneException e) {
                log.info("Client left before the report was finished");
                emitter.complete();
            } catch (RateLimiter.LimitReachedException | ResearchException | AiException e) {
                finishWithFailure(emitter, e.getMessage());
            } catch (RuntimeException e) {
                log.error("Report failed", e);
                finishWithFailure(emitter, "Something went wrong while making the report. Please try again.");
            }
        });
        return emitter;
    }

    /** A saved report, for share links. Costs no AI, so it is not rate limited. */
    @GetMapping("/reports/{id}")
    public ResponseEntity<?> saved(@PathVariable String id) {
        return store.find(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ApiErrors.ErrorResponse("This report was not found. It may have been deleted.")));
    }

    /** Parallel researchers report progress at the same time; SseEmitter needs one writer at a time. */
    private static void send(SseEmitter emitter, String name, Object data) {
        synchronized (emitter) {
            try {
                emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                throw new ClientGoneException(e);
            }
        }
    }

    private static void finishWithFailure(SseEmitter emitter, String message) {
        try {
            send(emitter, "failure", new ApiErrors.ErrorResponse(message));
            emitter.complete();
        } catch (ClientGoneException e) {
            emitter.complete();
        }
    }

    /**
     * The visitor's IP. Behind Render's proxy it is the last X-Forwarded-For entry (added by the proxy);
     * earlier entries are ignored because a visitor can fake them.
     */
    static String visitor(HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] parts = forwarded.split(",");
            return parts[parts.length - 1].strip();
        }
        return http.getRemoteAddr();
    }
}
