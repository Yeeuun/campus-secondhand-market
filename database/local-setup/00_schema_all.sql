-- ============================================================
-- 校园二手交易平台 · 本地全量建库脚本（一次性执行）
-- 用法：先在 Navicat 新建空库 campus_market(utf8mb4)，再运行本文件
-- 组成：A/B/C/D 的 9 份草案迁移 + E 的正式迁移 V001
-- 说明：草案尚未在全组冻结，本脚本仅用于本地跑通；表结构以各模块负责人最终版为准
-- ============================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ------------------------------------------------------------
-- [1/10] A · M01 账号与会话  <- V001__m01_auth.sql
-- ------------------------------------------------------------
-- M01 LOCAL DRAFT: V001 is NOT a team-frozen number. Coordinate before promotion.
-- MySQL 8.x / campus_market. Inspect existing tables BEFORE applying; no DROP, seed or overwrite.
-- Rollback: export data first; manually remove only these two M01 tables if no dependants exist.
CREATE TABLE `user` (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    nickname VARCHAR(64) NOT NULL,
    avatar_url VARCHAR(512) NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'user',
    status VARCHAR(16) NOT NULL DEFAULT 'active',
    registered_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_m01_user_email UNIQUE (email),
    CONSTRAINT ck_m01_user_role CHECK (role IN ('user','admin')),
    CONSTRAINT ck_m01_user_status CHECK (status IN ('active','banned'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE email_verification_code (
    email VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    code_digest CHAR(64) CHARACTER SET ascii NULL,
    expires_at DATETIME(6) NULL,
    sent_at DATETIME(6) NULL,
    failures INT NOT NULL DEFAULT 0,
    consumed BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (email),
    CONSTRAINT ck_m01_code_failures CHECK (failures BETWEEN 0 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- [2/10] A · M05 站内消息  <- V002__m05_messages.sql
-- ------------------------------------------------------------
-- M05 local draft; V002 is NOT reserved. Coordinate numbering before team application.
-- Apply only after M01 user migration. Never drop/recreate existing tables.
CREATE TABLE conversation (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 item_id BIGINT NOT NULL,
 buyer_id BIGINT NOT NULL,
 seller_id BIGINT NOT NULL,
 item_title VARCHAR(255) NOT NULL,
 buyer_read_id BIGINT NOT NULL DEFAULT 0,
 seller_read_id BIGINT NOT NULL DEFAULT 0,
 created_at DATETIME(6) NOT NULL,
 last_message_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_conversation_item_buyer UNIQUE(item_id,buyer_id),
 CONSTRAINT ck_conversation_participants CHECK(buyer_id <> seller_id),
 CONSTRAINT ck_conversation_cursors CHECK(buyer_read_id >= 0 AND seller_read_id >= 0),
 INDEX idx_conversation_buyer(buyer_id,id),
 INDEX idx_conversation_seller(seller_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE message (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 conversation_id BIGINT NOT NULL,
 sender_id BIGINT NOT NULL,
 content VARCHAR(500) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT fk_message_conversation FOREIGN KEY(conversation_id) REFERENCES conversation(id),
 CONSTRAINT ck_message_content CHECK(CHAR_LENGTH(content) BETWEEN 1 AND 500),
 INDEX idx_message_conversation(conversation_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ------------------------------------------------------------
-- [3/10] A · M01 个人简介字段  <- V003__m01_bio.sql
-- ------------------------------------------------------------
-- 本地草案：正式版本号须与团队协调；仅执行一次。
ALTER TABLE `user` ADD COLUMN bio VARCHAR(100) NULL;

-- ------------------------------------------------------------
-- [4/10] A · M05 系统通知类型  <- V004__m05_system_notice.sql
-- ------------------------------------------------------------
-- 本地草案：正式迁移编号待团队确认；请先备份并确认仅执行一次。
ALTER TABLE message
    MODIFY sender_id BIGINT NULL,
    ADD COLUMN msg_type VARCHAR(20) NOT NULL DEFAULT 'text',
    ADD COLUMN recipient_id BIGINT NULL,
    ADD COLUMN event_key VARCHAR(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
    ADD CONSTRAINT uq_message_event_key UNIQUE (event_key),
    ADD CONSTRAINT ck_message_type CHECK ((msg_type = 'text' AND sender_id IS NOT NULL AND recipient_id IS NULL AND event_key IS NULL) OR (msg_type = 'system_notice' AND sender_id IS NULL AND recipient_id IS NOT NULL AND event_key IS NOT NULL));

-- ------------------------------------------------------------
-- [5/10] A · M01/M05 时间戳  <- V005__m01_m05_timestamps.sql
-- ------------------------------------------------------------
-- 本地草案，编号待团队确认。先备份、核对当前表结构，仅执行一次。
-- user 注册时间准确；其他历史更新时间无法重建，按现有时间近似，空值使用迁移时刻。
ALTER TABLE `user` ADD COLUMN created_at DATETIME(6) NULL;
UPDATE `user` SET created_at=registered_at WHERE created_at IS NULL;
ALTER TABLE `user` MODIFY created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
ALTER TABLE email_verification_code ADD COLUMN created_at DATETIME(6) NULL, ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE email_verification_code SET created_at=COALESCE(sent_at,CURRENT_TIMESTAMP(6)), updated_at=COALESCE(sent_at,CURRENT_TIMESTAMP(6));
ALTER TABLE email_verification_code MODIFY created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE conversation ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE conversation SET updated_at=last_message_at WHERE updated_at IS NULL;
ALTER TABLE conversation MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE message ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE message SET updated_at=created_at WHERE updated_at IS NULL;
ALTER TABLE message MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);

-- ------------------------------------------------------------
-- [6/10] B · M02/M03 商品与收藏  <- V006__m02_m03_item.sql
-- ------------------------------------------------------------
-- 版本：V006（drafts 内的临时编号，非全组冻结编号；待全组统一后再定版）
-- 编号依据：drafts 中 V001/V002 已被 M01、M05 占用，A 另有 V003=m01_bio、V004=m05_system_notice、
--           V005=m01_m05_timestamps，本文件顺延取 V006
-- 所属模块：M02 商品（B）、M03 检索与收藏（B）
-- 用途：创建 item、item_image、favorite 三张表，仅供 M02/M03 使用。
-- 边界：category 由 M08（E）维护、user 由 M01（A）维护，本脚本不建表、不建物理外键，
--       跨模块只通过 Service 契约调用，因此 seller_id / category_id 仅作逻辑引用。
-- 精度：时间字段统一 DATETIME(6)，与 A 的迁移保持一致。
-- 执行：连接 campus_market 后手动按版本顺序执行；已共享的迁移不得回写。
-- 回滚：DROP TABLE favorite; DROP TABLE item_image; DROP TABLE item;
-- 字段依据：SRS V1.4 §5.2（商品三态、成色 1~4、描述不超过 1000 字）；
--           off_shelf_source / reject_reason 支撑 BR-P1-02-03「卖家可查看下架原因」
--           与 FR-P1-05-04「按下架来源区分详情可见性」

CREATE TABLE IF NOT EXISTS item (
  id               BIGINT         NOT NULL AUTO_INCREMENT,
  seller_id        BIGINT         NOT NULL COMMENT '发布者，逻辑引用 A 的 user.id',
  category_id      BIGINT         NOT NULL COMMENT '逻辑引用 E 的 category.id',
  title            VARCHAR(40)    NOT NULL,
  price            DECIMAL(10, 2) NOT NULL,
  `condition`      TINYINT        NOT NULL COMMENT '1 全新 / 2 几乎全新 / 3 轻微使用痕迹 / 4 明显使用痕迹',
  description      TEXT           NULL,
  status           VARCHAR(16)    NOT NULL DEFAULT 'on_sale' COMMENT 'on_sale / sold / off_shelf',
  audit_status     VARCHAR(16)    NOT NULL DEFAULT 'pending' COMMENT 'pending / approved / rejected',
  off_shelf_source VARCHAR(16)    NULL COMMENT 'seller / admin',
  reject_reason    VARCHAR(200)   NULL,
  created_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_status_created (status, created_at, id),
  KEY idx_category_status_price (category_id, status, price),
  KEY idx_seller_status (seller_id, status),
  KEY idx_audit_status (audit_status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品';

CREATE TABLE IF NOT EXISTS item_image (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  item_id    BIGINT       NOT NULL,
  url        VARCHAR(255) NOT NULL COMMENT '相对 URL，形如 /uploads/202612/xxx.jpg',
  sort_no    INT          NOT NULL DEFAULT 0,
  is_cover   TINYINT(1)   NOT NULL DEFAULT 0,
  created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_item_sort (item_id, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品图片';

CREATE TABLE IF NOT EXISTS favorite (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  user_id    BIGINT      NOT NULL COMMENT '逻辑引用 A 的 user.id',
  item_id    BIGINT      NOT NULL COMMENT '逻辑引用 M02 的 item.id',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_item (user_id, item_id),
  KEY idx_item (item_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品收藏';

-- ------------------------------------------------------------
-- [7/10] C · M04 订单  <- V007__m04_trade_order.sql
-- ------------------------------------------------------------
-- M04 draft only: V007 and the physical FK / ID policies are not team-frozen.
-- New-table proposal; inspect existing schema and history before promotion. Do not run as an upgrade.
-- Requires the agreed user and item schemas first. No mock dependencies or seed data.
-- DATETIME values are Asia/Shanghai wall time; session/server timezone for defaults must be aligned.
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
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- [8/10] D · M06/M07 评价与举报  <- V008__m06_m07_review_report.sql
-- ------------------------------------------------------------
-- MySQL 8.0+. Apply ONCE after A/B/C shared tables exist. No A/B/C tables are created here.
-- ABC baseline V001-V007 precedes this D draft. Cross-module foreign keys await A review; no root V002 is required.
CREATE TABLE review (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT NOT NULL, item_id BIGINT NOT NULL,
 from_user_id BIGINT NOT NULL, to_user_id BIGINT NOT NULL,
 level VARCHAR(10) NOT NULL, content VARCHAR(200) NOT NULL DEFAULT '',
 images JSON NOT NULL, is_auto_good BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_review_author UNIQUE(order_id,from_user_id),
 CONSTRAINT ck_review_level CHECK(level IN ('good','medium','bad')),
 INDEX idx_review_item(item_id,created_at,id),
 INDEX idx_review_recipient(to_user_id,created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Technical mutex table; one row per reporter+object, not a new product entity.
-- Never delete guard rows while submissions can run. A normal DELETE would break exclusion.
CREATE TABLE report_guard (
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 PRIMARY KEY(reporter_id,target_type,target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ------------------------------------------------------------
-- [9/10] 公共 · 上传记录  <- V009__shared_upload_record.sql
-- ------------------------------------------------------------
-- D integration metadata for review uploads; A/B code stays unchanged. Ownership must be reviewed with A.
-- Existing files have no inferred owner; no cross-module foreign keys are added.
CREATE TABLE upload_record (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL,
 `usage` VARCHAR(16) NOT NULL,
 url VARCHAR(255) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 UNIQUE KEY uq_upload_url(url),
 KEY idx_upload_owner_usage(owner_id,`usage`),
 CONSTRAINT ck_upload_usage CHECK (`usage` IN ('item','review'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ------------------------------------------------------------
-- [10/10] E · M08 分类与审计日志  <- V001__create_category_and_audit_log.sql
-- ------------------------------------------------------------
-- M08-owned tables for the first reviewed migration.
-- Apply this file once to each member's local campus_market database.

CREATE TABLE IF NOT EXISTS category (
    id BIGINT NOT NULL AUTO_INCREMENT,
    parent_id BIGINT NULL,
    parent_scope BIGINT GENERATED ALWAYS AS (COALESCE(parent_id, 0)) STORED,
    name VARCHAR(40) NOT NULL,
    level TINYINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_category_sibling_name (parent_scope, name),
    KEY idx_category_parent_enabled_sort (parent_id, enabled, sort_order, id),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES category (id),
    CONSTRAINT chk_category_level CHECK (level IN (1, 2)),
    CONSTRAINT chk_category_sort_order CHECK (sort_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id BIGINT NOT NULL,
    action VARCHAR(64) NOT NULL,
    reason VARCHAR(200) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_audit_log_created_id (created_at, id),
    KEY idx_audit_log_target (target_type, target_id, id),
    KEY idx_audit_log_actor (actor_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- [11/11] E · M08 审计明细表  <- M08__create_audit_log_detail.sql
-- ------------------------------------------------------------
-- Structured results for M08 actions whose affected IDs exceed audit_log.reason (200 chars).
CREATE TABLE IF NOT EXISTS audit_log_detail (
    audit_id BIGINT NOT NULL,
    detail_json JSON NOT NULL,
    PRIMARY KEY (audit_id),
    CONSTRAINT fk_audit_log_detail_log FOREIGN KEY (audit_id) REFERENCES audit_log (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET FOREIGN_KEY_CHECKS = 1;

-- 建库完成后应包含以下表：
--   user, email_verification_code, conversation, message,
--   item, item_image, favorite, trade_order, review, report,
--   report_guard, upload_record, category, audit_log
