CREATE TABLE IF NOT EXISTS user_notification (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES `user`(id),
 type VARCHAR(32) NOT NULL,
 title VARCHAR(120) NOT NULL,
 content VARCHAR(500) NOT NULL,
 ref_type VARCHAR(32) NOT NULL,
 ref_id BIGINT NOT NULL,
 is_read BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE(user_id,type,ref_id)
);
CREATE INDEX IF NOT EXISTS idx_m11_test_page ON user_notification(user_id,id);
CREATE INDEX IF NOT EXISTS idx_m11_test_unread ON user_notification(user_id,is_read,id);
