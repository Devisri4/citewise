package com.devisri.citewise.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A row in report (schema in db/migration/V1__create_report.sql). */
@Entity
@Table(name = "report")
public class SavedReport {

    @Id
    @Column(length = 12)
    private String id;

    @Column(nullable = false, length = 500)
    private String question;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "report_json", nullable = false, columnDefinition = "TEXT")
    private String reportJson;

    protected SavedReport() {
        // for JPA
    }

    public SavedReport(String id, String question, Instant createdAt, String reportJson) {
        this.id = id;
        this.question = question;
        this.createdAt = createdAt;
        this.reportJson = reportJson;
    }

    public String getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getReportJson() {
        return reportJson;
    }
}
