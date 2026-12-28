CREATE TABLE IF NOT EXISTS `user` (id BIGINT PRIMARY KEY, nickname VARCHAR(64) NOT NULL, status VARCHAR(16) NOT NULL, credit_score INT NOT NULL DEFAULT 100 CHECK(credit_score BETWEEN 0 AND 120));
CREATE TABLE IF NOT EXISTS item (id BIGINT PRIMARY KEY, seller_id BIGINT NOT NULL);
CREATE TABLE IF NOT EXISTS trade_order (id BIGINT PRIMARY KEY, item_id BIGINT NOT NULL, buyer_id BIGINT NOT NULL, seller_id BIGINT NOT NULL, status VARCHAR(20) NOT NULL, completed_at DATETIME);
CREATE SEQUENCE IF NOT EXISTS demo_order_sequence START WITH 1000;
CREATE TABLE IF NOT EXISTS review (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL, item_id BIGINT NOT NULL,
 from_user_id BIGINT NOT NULL, to_user_id BIGINT NOT NULL, level VARCHAR(10) NOT NULL,
 -- H2 counts UTF-16 units; 400 units accommodate the API's 200 Unicode code points.
 -- Production MySQL utf8mb4 uses VARCHAR(200), see database/migrations/V001.
 content VARCHAR(400), images TEXT NOT NULL, is_auto_good BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME NOT NULL, is_hidden BOOLEAN NOT NULL DEFAULT FALSE,
 updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, CONSTRAINT uq_review_author UNIQUE(order_id,from_user_id)
);
CREATE INDEX IF NOT EXISTS idx_review_item ON review(item_id,created_at,id);
CREATE INDEX IF NOT EXISTS idx_review_recipient ON review(to_user_id,created_at,id);
CREATE TABLE IF NOT EXISTS report (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL,
 target_id BIGINT NOT NULL, order_id BIGINT, reason VARCHAR(32) NOT NULL, description VARCHAR(400),
 status VARCHAR(16) NOT NULL DEFAULT 'pending', resolution VARCHAR(1000), created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_report_duplicate ON report(reporter_id,target_type,target_id,created_at);
CREATE TABLE IF NOT EXISTS report_guard (
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 PRIMARY KEY(reporter_id,target_type,target_id)
);
CREATE TABLE IF NOT EXISTS demo_upload (url VARCHAR(255) PRIMARY KEY, owner_id BIGINT NOT NULL, `usage` VARCHAR(16) NOT NULL);
CREATE TABLE IF NOT EXISTS credit_score_log (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL,
 delta INT NOT NULL, balance INT NOT NULL CHECK(balance BETWEEN 0 AND 120), requested_delta INT NOT NULL,
 reason_type VARCHAR(32) NOT NULL, source_type VARCHAR(16) NOT NULL, ref_id BIGINT NOT NULL,
 is_void BOOLEAN NOT NULL DEFAULT FALSE, created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,
 CONSTRAINT uq_credit_source UNIQUE(source_type,ref_id)
);
CREATE INDEX IF NOT EXISTS idx_credit_user ON credit_score_log(user_id,id);
CREATE TABLE IF NOT EXISTS demo_credit_admin (user_id BIGINT PRIMARY KEY);
CREATE TABLE IF NOT EXISTS demo_credit_penalty (report_id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL, reason_type VARCHAR(32) NOT NULL, deduction INT NOT NULL);
CREATE TABLE IF NOT EXISTS audit_log (id BIGINT AUTO_INCREMENT PRIMARY KEY, admin_id BIGINT NOT NULL, action VARCHAR(32) NOT NULL, target_id BIGINT NOT NULL, reason VARCHAR(1000) NOT NULL, created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL);
-- Upgrade existing local H2 demos without deleting their data. Not production migration SQL.
ALTER TABLE `user` ADD COLUMN IF NOT EXISTS credit_score INT NOT NULL DEFAULT 100;
ALTER TABLE review ADD COLUMN IF NOT EXISTS is_hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE review ADD COLUMN IF NOT EXISTS updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
CREATE TABLE IF NOT EXISTS credit_maintenance(id INT PRIMARY KEY,paused BOOLEAN NOT NULL,last_review_id BIGINT NOT NULL);
INSERT INTO credit_maintenance SELECT 1,FALSE,0 WHERE NOT EXISTS(SELECT 1 FROM credit_maintenance WHERE id=1);
CREATE TABLE IF NOT EXISTS credit_backfill_lock(id INT PRIMARY KEY);
INSERT INTO credit_backfill_lock SELECT 1 WHERE NOT EXISTS(SELECT 1 FROM credit_backfill_lock WHERE id=1);
