CREATE TABLE ai_audit_record (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    target_type VARCHAR(16) NOT NULL,
    target_id BIGINT NOT NULL,
    source_key VARCHAR(80) NOT NULL,
    risk_level VARCHAR(8),
    risk_points VARCHAR(255),
    summary VARCHAR(500),
    suggestion VARCHAR(40),
    status VARCHAR(12) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    reviewed_by BIGINT,
    review_decision VARCHAR(24),
    UNIQUE KEY uq_ai_audit_source (target_type, target_id, source_key),
    KEY idx_ai_audit_created (created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
