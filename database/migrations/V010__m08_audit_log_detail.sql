-- Structured results for M08 actions whose affected IDs exceed audit_log.reason (200 chars).
CREATE TABLE IF NOT EXISTS audit_log_detail (
    audit_id BIGINT NOT NULL,
    detail_json JSON NOT NULL,
    PRIMARY KEY (audit_id),
    CONSTRAINT fk_audit_log_detail_log FOREIGN KEY (audit_id) REFERENCES audit_log (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
