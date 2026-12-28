-- Test-only owner-module adapters use these fixture tables in a randomly named scratch schema.
CREATE TABLE `user` (id BIGINT PRIMARY KEY,nickname VARCHAR(64) NOT NULL,status VARCHAR(16) NOT NULL);
CREATE TABLE item (id BIGINT PRIMARY KEY,seller_id BIGINT NOT NULL);
CREATE TABLE trade_order (id BIGINT PRIMARY KEY,item_id BIGINT NOT NULL,buyer_id BIGINT NOT NULL,seller_id BIGINT NOT NULL,status VARCHAR(20) NOT NULL,completed_at DATETIME(6));
CREATE TABLE demo_upload (url VARCHAR(255) PRIMARY KEY,owner_id BIGINT NOT NULL,`usage` VARCHAR(16) NOT NULL);
CREATE TABLE demo_credit_admin (user_id BIGINT PRIMARY KEY);
CREATE TABLE demo_credit_penalty (report_id BIGINT PRIMARY KEY,user_id BIGINT NOT NULL,reason_type VARCHAR(32) NOT NULL,deduction INT NOT NULL);
CREATE TABLE audit_log (id BIGINT AUTO_INCREMENT PRIMARY KEY,admin_id BIGINT NOT NULL,action VARCHAR(32) NOT NULL,target_id BIGINT NOT NULL,reason VARCHAR(1000) NOT NULL,created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL);
