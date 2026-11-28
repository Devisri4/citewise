package com.devisri.citewise.store;

import com.devisri.citewise.report.Report;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Saves finished reports and loads them back for share links. */
@Service
public class ReportStore {

    private static final Logger log = LoggerFactory.getLogger(ReportStore.class);
    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{12}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SavedReportRepository repository;
    private final ObjectMapper json;

    public ReportStore(SavedReportRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    /** A new random 12-character id that is safe to put in a link (72 bits, so it cannot be guessed). */
    public static String newId() {
        byte[] bytes = new byte[9];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Saves the report. A database problem is logged and reported as {@code false} instead of failing the report:
     * the user still sees the result, only the share link will not work.
     */
    public boolean save(Report report) {
        try {
            repository.saveAndFlush(new SavedReport(report.id(), truncate(report.question(), 500),
                    report.createdAt(), json.writeValueAsString(report)));
            return true;
        } catch (JsonProcessingException | RuntimeException e) {
            log.error("Could not save report {}: {}", report.id(), e.getMessage());
            return false;
        }
    }

    public Optional<Report> find(String id) {
        if (id == null || !ID.matcher(id).matches()) {
            return Optional.empty();
        }
        return repository.findById(id).map(saved -> {
            try {
                return json.readValue(saved.getReportJson(), Report.class).withSaved(true);
            } catch (JsonProcessingException e) {
                log.error("Saved report {} could not be read: {}", id, e.getMessage());
                return null;
            }
        });
    }

    private static String truncate(String s, int max) {
        return s == null ? "" : s.length() <= max ? s : s.substring(0, max);
    }
}
