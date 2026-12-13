CREATE TABLE IF NOT EXISTS `user` (id BIGINT PRIMARY KEY, nickname VARCHAR(64) NOT NULL, status VARCHAR(16) NOT NULL);
CREATE TABLE IF NOT EXISTS item (id BIGINT PRIMARY KEY, seller_id BIGINT NOT NULL);
CREATE TABLE IF NOT EXISTS trade_order (id BIGINT PRIMARY KEY, item_id BIGINT NOT NULL, buyer_id BIGINT NOT NULL, seller_id BIGINT NOT NULL, status VARCHAR(20) NOT NULL, completed_at DATETIME);
CREATE SEQUENCE IF NOT EXISTS demo_order_sequence START WITH 1000;
CREATE TABLE IF NOT EXISTS review (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL, item_id BIGINT NOT NULL,
 from_user_id BIGINT NOT NULL, to_user_id BIGINT NOT NULL, level VARCHAR(10) NOT NULL,
 -- H2 counts UTF-16 units; 400 units accommodate the API's 200 Unicode code points.
 -- Production MySQL utf8mb4 uses VARCHAR(200), see database/migrations/V001.
 content VARCHAR(400), images TEXT NOT NULL, is_auto_good BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME NOT NULL, CONSTRAINT uq_review_author UNIQUE(order_id,from_user_id)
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
