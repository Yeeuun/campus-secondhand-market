CREATE TABLE IF NOT EXISTS `user` (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE,
 nickname VARCHAR(64) NOT NULL, avatar_url VARCHAR(512), bio VARCHAR(200), role VARCHAR(16) NOT NULL DEFAULT 'user',
 status VARCHAR(16) NOT NULL DEFAULT 'active',registered_at TIMESTAMP(6) NOT NULL,updated_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE IF NOT EXISTS email_verification_code (
 email VARCHAR(254) PRIMARY KEY,code_digest CHAR(64),expires_at TIMESTAMP(6),sent_at TIMESTAMP(6),
 failures INT NOT NULL DEFAULT 0, consumed BOOLEAN NOT NULL DEFAULT TRUE,
 CHECK(failures BETWEEN 0 AND 5)
);

CREATE TABLE IF NOT EXISTS conversation (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,item_id BIGINT NOT NULL,buyer_id BIGINT NOT NULL,seller_id BIGINT NOT NULL,
 item_title VARCHAR(255) NOT NULL,buyer_read_id BIGINT NOT NULL DEFAULT 0,seller_read_id BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMP(6) NOT NULL,last_message_at TIMESTAMP(6) NOT NULL,
 UNIQUE(item_id,buyer_id),CHECK(buyer_id<>seller_id)
);
CREATE TABLE IF NOT EXISTS user_block (
 blocker_id BIGINT NOT NULL, blocked_id BIGINT NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(blocker_id,blocked_id), CHECK(blocker_id<>blocked_id)
);
CREATE TABLE IF NOT EXISTS message (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,conversation_id BIGINT NOT NULL,sender_id BIGINT, recipient_id BIGINT, event_key VARCHAR(160) UNIQUE, msg_type VARCHAR(20) NOT NULL DEFAULT 'text',
 -- H2 counts UTF-16 units; MySQL utf8mb4 VARCHAR(500) counts code points.
 content VARCHAR(1000) NOT NULL,created_at TIMESTAMP(6) NOT NULL,
 FOREIGN KEY(conversation_id) REFERENCES conversation(id)
);
CREATE INDEX IF NOT EXISTS idx_m05_test_message ON message(conversation_id,id);


CREATE TABLE IF NOT EXISTS item (
  id               BIGINT         NOT NULL AUTO_INCREMENT,
  seller_id        BIGINT         NOT NULL,
  category_id      BIGINT         NOT NULL,
  title            VARCHAR(40)    NOT NULL,
  price            DECIMAL(10, 2) NOT NULL,
  `condition`      TINYINT        NOT NULL,
  description      TEXT           NULL,
  status           VARCHAR(16)    NOT NULL DEFAULT 'on_sale',
  audit_status     VARCHAR(16)    NOT NULL DEFAULT 'pending',
  off_shelf_source VARCHAR(16)    NULL,
  reject_reason    VARCHAR(200)   NULL,
  created_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_status_created (status, created_at, id),
  KEY idx_category_status_price (category_id, status, price),
  KEY idx_seller_status (seller_id, status),
  KEY idx_audit_status (audit_status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品';

CREATE TABLE IF NOT EXISTS item_image (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  item_id    BIGINT       NOT NULL,
  url        VARCHAR(255) NOT NULL,
  sort_no    INT          NOT NULL DEFAULT 0,
  is_cover   TINYINT(1)   NOT NULL DEFAULT 0,
  created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_item_sort (item_id, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品图片';

CREATE TABLE IF NOT EXISTS favorite (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  user_id    BIGINT      NOT NULL,
  item_id    BIGINT      NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_item (user_id, item_id),
  KEY idx_item (item_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品收藏';
CREATE TABLE trade_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    item_id BIGINT NOT NULL,
    item_title_snapshot VARCHAR(40) NOT NULL,
    item_price_snapshot DECIMAL(10,2) NOT NULL,
    item_cover_snapshot VARCHAR(255) NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    appoint_time DATETIME(6) NOT NULL,
    appoint_place VARCHAR(100) NOT NULL,
    agreed_at DATETIME(6) NULL,
    buyer_confirmed_at DATETIME(6) NULL,
    seller_confirmed_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    cancel_by VARCHAR(16) NULL,
    cancel_reason VARCHAR(200) NULL,
    cancelled_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_m04_buyer_created_id (buyer_id, created_at, id),
    KEY idx_m04_seller_created_id (seller_id, created_at, id),
    KEY idx_m04_item_status_id (item_id, status, id),
    KEY idx_m04_item_buyer_status (item_id, buyer_id, status),
    KEY idx_m04_status_appoint_id (status, appoint_time, id),
    KEY idx_m04_status_completed_id (status, completed_at, id),
    KEY idx_m04_seller_status_item (seller_id, status, item_id),
    CONSTRAINT fk_m04_order_item FOREIGN KEY (item_id) REFERENCES item (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_m04_order_buyer FOREIGN KEY (buyer_id) REFERENCES `user` (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_m04_order_seller FOREIGN KEY (seller_id) REFERENCES `user` (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_m04_order_status CHECK (status IN
        ('pending_confirm', 'pending_trade', 'completed', 'rejected', 'cancelled')),
    CONSTRAINT chk_m04_order_cancel_by CHECK (cancel_by IS NULL OR cancel_by IN
        ('buyer', 'seller', 'admin', 'system'))
);
CREATE TABLE review (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT NOT NULL, item_id BIGINT NOT NULL,
 from_user_id BIGINT NOT NULL, to_user_id BIGINT NOT NULL,
 level VARCHAR(10) NOT NULL, content VARCHAR(200) NOT NULL DEFAULT '',
 images TEXT NOT NULL, is_auto_good BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_review_author UNIQUE(order_id,from_user_id),
 CONSTRAINT ck_review_level CHECK(level IN ('good','medium','bad')),
 INDEX idx_review_item(item_id,created_at,id),
 INDEX idx_review_recipient(to_user_id,created_at,id)
);

CREATE TABLE report (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 order_id BIGINT NULL, reason VARCHAR(32) NOT NULL, description VARCHAR(200) NOT NULL DEFAULT '',
 status VARCHAR(16) NOT NULL DEFAULT 'pending', resolution VARCHAR(500),
 created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
 CONSTRAINT ck_report_type CHECK(target_type IN ('item','user','order')),
 CONSTRAINT ck_report_status CHECK(status IN ('pending','processed','rejected')),
 INDEX idx_report_duplicate(reporter_id,target_type,target_id,created_at),
 INDEX idx_report_queue(status,created_at,id)
);

CREATE TABLE report_guard (
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 PRIMARY KEY(reporter_id,target_type,target_id)
);
CREATE TABLE upload_record (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL,
 `usage` VARCHAR(16) NOT NULL,
 url VARCHAR(255) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 UNIQUE KEY uq_upload_url(url),
 KEY idx_upload_owner_usage(owner_id,`usage`),
 CONSTRAINT ck_upload_usage CHECK (`usage` IN ('item','review'))
);
ALTER TABLE `user` ADD COLUMN credit_score INT NOT NULL DEFAULT 100;
ALTER TABLE review ADD COLUMN is_hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE review ADD COLUMN updated_at DATETIME DEFAULT CURRENT_TIMESTAMP;
CREATE TABLE IF NOT EXISTS credit_score_log (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL,
 delta INT NOT NULL, balance INT NOT NULL CHECK(balance BETWEEN 0 AND 120), requested_delta INT NOT NULL,
 reason_type VARCHAR(32) NOT NULL, source_type VARCHAR(16) NOT NULL, ref_id BIGINT NOT NULL,
 is_void BOOLEAN NOT NULL DEFAULT FALSE, created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,
 CONSTRAINT uq_credit_source UNIQUE(source_type,ref_id)
);
CREATE TABLE IF NOT EXISTS credit_maintenance(id INT PRIMARY KEY,paused BOOLEAN NOT NULL,last_review_id BIGINT NOT NULL);
INSERT INTO credit_maintenance SELECT 1,FALSE,0 WHERE NOT EXISTS(SELECT 1 FROM credit_maintenance WHERE id=1);
CREATE TABLE IF NOT EXISTS credit_backfill_lock(id INT PRIMARY KEY);
INSERT INTO credit_backfill_lock SELECT 1 WHERE NOT EXISTS(SELECT 1 FROM credit_backfill_lock WHERE id=1);
