package com.devisri.citewise.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.sql.Timestamp;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Proves the Flyway migration works on real Postgres (what Neon runs). GitHub CI has Docker; here it is skipped. */
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationContainerTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void migrationCreatesTheReportTableAndRowsCanBeStoredAndRead() throws Exception {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();

        try (var conn = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            try (var insert = conn.prepareStatement("INSERT INTO report (id, question, created_at, report_json) VALUES (?, ?, ?, ?)")) {
                insert.setString(1, "abcdefghijkl");
                insert.setString(2, "What is Kafka?");
                insert.setTimestamp(3, Timestamp.valueOf("2026-01-01 00:00:00"));
                insert.setString(4, "{\"ok\":true}");
                insert.executeUpdate();
            }
            try (var rs = conn.createStatement().executeQuery("SELECT report_json FROM report WHERE id = 'abcdefghijkl'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("{\"ok\":true}");
            }
        }
    }
}
