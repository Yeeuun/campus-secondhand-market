-- TEST DATABASE ONLY. Minimal A/B/C fixtures; never deploy as production tables.
CREATE TABLE `user`(id BIGINT PRIMARY KEY,nickname VARCHAR(64) NOT NULL,status VARCHAR(16) NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE item(id BIGINT PRIMARY KEY,seller_id BIGINT NOT NULL) ENGINE=InnoDB;
CREATE TABLE trade_order(id BIGINT PRIMARY KEY,item_id BIGINT NOT NULL,buyer_id BIGINT NOT NULL,seller_id BIGINT NOT NULL,status VARCHAR(20) NOT NULL,completed_at DATETIME(6)) ENGINE=InnoDB;
CREATE INDEX idx_order_completion ON trade_order(status,completed_at,id);
CREATE TABLE demo_upload(url VARCHAR(255) PRIMARY KEY,owner_id BIGINT NOT NULL,`usage` VARCHAR(16) NOT NULL) ENGINE=InnoDB;
