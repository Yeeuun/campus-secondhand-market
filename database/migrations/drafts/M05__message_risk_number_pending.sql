-- Coordinate a team migration number before applying. Requires conversation and message.
-- Only event identifiers and timestamps are stored. No message text or credentials.
CREATE TABLE m05_risk_event (
    source_key VARCHAR(80) NOT NULL PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    message_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_m05_risk_conversation FOREIGN KEY (conversation_id) REFERENCES conversation(id),
    CONSTRAINT fk_m05_risk_message FOREIGN KEY (message_id) REFERENCES message(id),
    UNIQUE KEY uq_m05_risk_message (message_id),
    KEY idx_m05_risk_cooldown (conversation_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
