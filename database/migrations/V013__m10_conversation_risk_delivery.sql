ALTER TABLE ai_audit_record ADD COLUMN risk_delivery_due_at DATETIME(6) NULL;
CREATE INDEX idx_ai_audit_risk_delivery ON ai_audit_record (risk_delivery_due_at, id);
