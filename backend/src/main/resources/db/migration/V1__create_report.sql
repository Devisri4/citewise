-- One saved report. The full report is stored as JSON so the share page shows exactly what was verified.
CREATE TABLE report (
    id           VARCHAR(12)              PRIMARY KEY,
    question     VARCHAR(500)             NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    report_json  TEXT                     NOT NULL
);

CREATE INDEX idx_report_created_at ON report (created_at);
