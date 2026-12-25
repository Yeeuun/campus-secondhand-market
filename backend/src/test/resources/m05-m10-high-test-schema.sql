CREATE TABLE ai_audit_record (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL, source_key VARCHAR(80) NOT NULL,
 risk_level VARCHAR(8), risk_points VARCHAR(255), summary VARCHAR(500), suggestion VARCHAR(40),
 status VARCHAR(12) NOT NULL, created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 reviewed_by BIGINT, review_decision VARCHAR(24), risk_delivery_due_at TIMESTAMP(6),
 UNIQUE(target_type,target_id,source_key)
);
