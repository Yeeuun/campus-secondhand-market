CREATE TABLE IF NOT EXISTS conversation (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,item_id BIGINT NOT NULL,buyer_id BIGINT NOT NULL,seller_id BIGINT NOT NULL,
 item_title VARCHAR(255) NOT NULL,buyer_read_id BIGINT NOT NULL DEFAULT 0,seller_read_id BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMP(6) NOT NULL,last_message_at TIMESTAMP(6) NOT NULL,
 UNIQUE(item_id,buyer_id),CHECK(buyer_id<>seller_id)
);
CREATE TABLE IF NOT EXISTS message (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,conversation_id BIGINT NOT NULL,sender_id BIGINT, recipient_id BIGINT, event_key VARCHAR(160) UNIQUE, msg_type VARCHAR(20) NOT NULL DEFAULT 'text',
 -- H2 counts UTF-16 units; MySQL utf8mb4 VARCHAR(500) counts code points.
 content VARCHAR(1000) NOT NULL,created_at TIMESTAMP(6) NOT NULL,
 FOREIGN KEY(conversation_id) REFERENCES conversation(id)
);
CREATE INDEX IF NOT EXISTS idx_m05_test_message ON message(conversation_id,id);
CREATE TABLE IF NOT EXISTS m05_risk_event (
 source_key VARCHAR(80) PRIMARY KEY, conversation_id BIGINT NOT NULL REFERENCES conversation(id),
 message_id BIGINT NOT NULL UNIQUE REFERENCES message(id), created_at TIMESTAMP(6) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_m05_risk_cooldown ON m05_risk_event(conversation_id,created_at);
CREATE TABLE IF NOT EXISTS user_block (
 blocker_id BIGINT NOT NULL,blocked_id BIGINT NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 PRIMARY KEY(blocker_id,blocked_id),CHECK(blocker_id<>blocked_id),
 FOREIGN KEY(blocker_id) REFERENCES `user`(id),FOREIGN KEY(blocked_id) REFERENCES `user`(id)
);
CREATE INDEX IF NOT EXISTS idx_m13_test_reverse ON user_block(blocked_id,blocker_id);
