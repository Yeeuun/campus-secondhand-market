-- ============================================================
-- 校园二手交易平台 · 结构基线（Sprint2 冻结版）
-- 来源：campus_market_sprint2 只读导出 22 张表 + V016 内联的 2 张 M09 维护表
--       （credit_maintenance / credit_backfill_lock），共 24 张表 + schema_version，
--       无视图/触发器/存储过程
-- 规则：本文件一经冻结【不要在部署时修改】。它已包含 database/migrations
--       V001–V019 的全部最终结果；后续新增变更按团队号段写 V02x__*.sql，
--       由 deploy/db-apply.ps1 应用到已有库（本文件里的版本无需重跑）。
-- 特性：全部 IF NOT EXISTS，可安全重复执行；不 DROP、不覆盖数据。
-- ============================================================
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;


/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `ai_audit_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `target_type` varchar(16) NOT NULL,
  `target_id` bigint NOT NULL,
  `source_key` varchar(80) NOT NULL,
  `risk_level` varchar(8) DEFAULT NULL,
  `risk_points` varchar(255) DEFAULT NULL,
  `summary` varchar(500) DEFAULT NULL,
  `suggestion` varchar(40) DEFAULT NULL,
  `status` varchar(12) NOT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  `reviewed_by` bigint DEFAULT NULL,
  `review_decision` varchar(24) DEFAULT NULL,
  `risk_delivery_due_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_ai_audit_source` (`target_type`,`target_id`,`source_key`),
  KEY `idx_ai_audit_created` (`created_at`,`id`),
  KEY `idx_ai_audit_risk_delivery` (`risk_delivery_due_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `actor_id` bigint NOT NULL,
  `target_type` varchar(32) NOT NULL,
  `target_id` bigint NOT NULL,
  `action` varchar(64) NOT NULL,
  `reason` varchar(200) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_audit_log_created_id` (`created_at`,`id`),
  KEY `idx_audit_log_target` (`target_type`,`target_id`,`id`),
  KEY `idx_audit_log_actor` (`actor_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `audit_log_detail` (
  `audit_id` bigint NOT NULL,
  `detail_json` json NOT NULL,
  PRIMARY KEY (`audit_id`),
  CONSTRAINT `fk_audit_log_detail_log` FOREIGN KEY (`audit_id`) REFERENCES `audit_log` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `parent_id` bigint DEFAULT NULL,
  `parent_scope` bigint GENERATED ALWAYS AS (coalesce(`parent_id`,0)) STORED,
  `name` varchar(40) NOT NULL,
  `level` tinyint NOT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `enabled` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_category_sibling_name` (`parent_scope`,`name`),
  KEY `idx_category_parent_enabled_sort` (`parent_id`,`enabled`,`sort_order`,`id`),
  CONSTRAINT `fk_category_parent` FOREIGN KEY (`parent_id`) REFERENCES `category` (`id`),
  CONSTRAINT `chk_category_level` CHECK ((`level` in (1,2))),
  CONSTRAINT `chk_category_sort_order` CHECK ((`sort_order` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `item_id` bigint NOT NULL,
  `buyer_id` bigint NOT NULL,
  `seller_id` bigint NOT NULL,
  `item_title` varchar(255) NOT NULL,
  `buyer_read_id` bigint NOT NULL DEFAULT '0',
  `seller_read_id` bigint NOT NULL DEFAULT '0',
  `created_at` datetime(6) NOT NULL,
  `last_message_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_conversation_item_buyer` (`item_id`,`buyer_id`),
  KEY `idx_conversation_buyer` (`buyer_id`,`id`),
  KEY `idx_conversation_seller` (`seller_id`,`id`),
  CONSTRAINT `ck_conversation_cursors` CHECK (((`buyer_read_id` >= 0) and (`seller_read_id` >= 0))),
  CONSTRAINT `ck_conversation_participants` CHECK ((`buyer_id` <> `seller_id`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
-- M09 信誉回填维护（来自 database/migrations/V016__m09_credit_maintenance.sql，已内联）
CREATE TABLE IF NOT EXISTS `credit_maintenance` (
  `id` int NOT NULL,
  `paused` tinyint(1) NOT NULL DEFAULT '0',
  `last_review_id` bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_credit_maintenance_id` CHECK ((`id` = 1)),
  CONSTRAINT `ck_credit_maintenance_cursor` CHECK ((`last_review_id` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/* 单行状态表：多实例共享暂停状态与回填游标，重启后保持 */
INSERT IGNORE INTO `credit_maintenance` (`id`,`paused`,`last_review_id`) VALUES (1,0,0);
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `credit_backfill_lock` (
  `id` int NOT NULL,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_credit_backfill_lock_id` CHECK ((`id` = 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/* 回填分页串行化用；与 credit_maintenance 分开，暂停时仍能被在线请求读取 */
INSERT IGNORE INTO `credit_backfill_lock` (`id`) VALUES (1);
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `credit_score_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `delta` int NOT NULL,
  `balance` int NOT NULL,
  `requested_delta` int NOT NULL,
  `reason_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `source_type` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `ref_id` bigint NOT NULL,
  `is_void` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_credit_source` (`source_type`,`ref_id`),
  KEY `idx_credit_user` (`user_id`,`id`),
  CONSTRAINT `fk_credit_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`),
  CONSTRAINT `ck_credit_balance` CHECK ((`balance` between 0 and 120)),
  CONSTRAINT `ck_credit_reason` CHECK ((`reason_type` in (_utf8mb4'review',_utf8mb4'no_show_penalty',_utf8mb4'violation_penalty',_utf8mb4'review_hidden_recalc'))),
  CONSTRAINT `ck_credit_source` CHECK ((`source_type` in (_utf8mb4'review',_utf8mb4'report',_utf8mb4'hide')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `email_verification_code` (
  `email` varchar(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `code_digest` char(64) CHARACTER SET ascii COLLATE ascii_general_ci DEFAULT NULL,
  `expires_at` datetime(6) DEFAULT NULL,
  `sent_at` datetime(6) DEFAULT NULL,
  `failures` int NOT NULL DEFAULT '0',
  `consumed` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`email`),
  CONSTRAINT `ck_m01_code_failures` CHECK ((`failures` between 0 and 5))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `favorite` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '逻辑引用 A 的 user.id',
  `item_id` bigint NOT NULL COMMENT '逻辑引用 M02 的 item.id',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_item` (`user_id`,`item_id`),
  KEY `idx_item` (`item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品收藏';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `seller_id` bigint NOT NULL COMMENT '发布者，逻辑引用 A 的 user.id',
  `category_id` bigint NOT NULL COMMENT '逻辑引用 E 的 category.id',
  `title` varchar(40) NOT NULL,
  `price` decimal(10,2) NOT NULL,
  `condition` tinyint NOT NULL COMMENT '1 全新 / 2 几乎全新 / 3 轻微使用痕迹 / 4 明显使用痕迹',
  `description` text,
  `status` varchar(16) NOT NULL DEFAULT 'on_sale' COMMENT 'on_sale / sold / off_shelf',
  `audit_status` varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending / approved / rejected',
  `off_shelf_source` varchar(16) DEFAULT NULL COMMENT 'seller / admin',
  `reject_reason` varchar(200) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  KEY `idx_status_created` (`status`,`created_at`,`id`),
  KEY `idx_category_status_price` (`category_id`,`status`,`price`),
  KEY `idx_seller_status` (`seller_id`,`status`),
  KEY `idx_audit_status` (`audit_status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `item_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `item_id` bigint NOT NULL,
  `url` varchar(255) NOT NULL COMMENT '相对 URL，形如 /uploads/202612/xxx.jpg',
  `sort_no` int NOT NULL DEFAULT '0',
  `is_cover` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  KEY `idx_item_sort` (`item_id`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品图片';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `keyword_subscription` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '订阅用户，逻辑引用 A 的 user.id',
  `keyword` varchar(30) NOT NULL COMMENT '订阅关键词，最长 30 字',
  `category_id` bigint DEFAULT NULL COMMENT '可选分类过滤，逻辑引用 E 的 category.id',
  `max_price` decimal(10,2) DEFAULT NULL COMMENT '可选最高价过滤（含）',
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '1 启用 / 0 停用',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_keyword` (`user_id`,`keyword`),
  KEY `idx_enabled_category_price` (`enabled`,`category_id`,`max_price`),
  KEY `idx_user_created` (`user_id`,`created_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品关键词订阅';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `m05_risk_event` (
  `source_key` varchar(80) NOT NULL,
  `conversation_id` bigint NOT NULL,
  `message_id` bigint NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`source_key`),
  UNIQUE KEY `uq_m05_risk_message` (`message_id`),
  KEY `idx_m05_risk_cooldown` (`conversation_id`,`created_at`),
  CONSTRAINT `fk_m05_risk_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`),
  CONSTRAINT `fk_m05_risk_message` FOREIGN KEY (`message_id`) REFERENCES `message` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `conversation_id` bigint NOT NULL,
  `sender_id` bigint DEFAULT NULL,
  `content` varchar(500) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `msg_type` varchar(20) NOT NULL DEFAULT 'text',
  `recipient_id` bigint DEFAULT NULL,
  `event_key` varchar(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL,
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_message_event_key` (`event_key`),
  KEY `idx_message_conversation` (`conversation_id`,`id`),
  CONSTRAINT `fk_message_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`),
  CONSTRAINT `ck_message_content` CHECK ((char_length(`content`) between 1 and 500)),
  CONSTRAINT `ck_message_type` CHECK ((((`msg_type` = _utf8mb4'text') and (`sender_id` is not null) and (`recipient_id` is null) and (`event_key` is null)) or ((`msg_type` = _utf8mb4'system_notice') and (`sender_id` is null) and (`recipient_id` is not null) and (`event_key` is not null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reporter_id` bigint NOT NULL,
  `target_type` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `target_id` bigint NOT NULL,
  `order_id` bigint DEFAULT NULL,
  `reason` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '',
  `status` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'pending',
  `resolution` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_report_duplicate` (`reporter_id`,`target_type`,`target_id`,`created_at`),
  KEY `idx_report_queue` (`status`,`created_at`,`id`),
  CONSTRAINT `ck_report_status` CHECK ((`status` in (_utf8mb4'pending',_utf8mb4'processed',_utf8mb4'rejected'))),
  CONSTRAINT `ck_report_type` CHECK ((`target_type` in (_utf8mb4'item',_utf8mb4'user',_utf8mb4'order')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `report_guard` (
  `reporter_id` bigint NOT NULL,
  `target_type` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `target_id` bigint NOT NULL,
  PRIMARY KEY (`reporter_id`,`target_type`,`target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `review` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `item_id` bigint NOT NULL,
  `from_user_id` bigint NOT NULL,
  `to_user_id` bigint NOT NULL,
  `level` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '',
  `images` json NOT NULL,
  `is_auto_good` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime(6) NOT NULL,
  `is_hidden` tinyint(1) NOT NULL DEFAULT '0',
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_review_author` (`order_id`,`from_user_id`),
  KEY `idx_review_item` (`item_id`,`created_at`,`id`),
  KEY `idx_review_recipient` (`to_user_id`,`created_at`,`id`),
  CONSTRAINT `ck_review_level` CHECK ((`level` in (_utf8mb4'good',_utf8mb4'medium',_utf8mb4'bad')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `trade_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `item_id` bigint NOT NULL,
  `item_title_snapshot` varchar(40) NOT NULL,
  `item_price_snapshot` decimal(10,2) NOT NULL,
  `item_cover_snapshot` varchar(255) NOT NULL,
  `buyer_id` bigint NOT NULL,
  `seller_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `appoint_time` datetime(6) NOT NULL,
  `appoint_place` varchar(100) NOT NULL,
  `agreed_at` datetime(6) DEFAULT NULL,
  `buyer_confirmed_at` datetime(6) DEFAULT NULL,
  `seller_confirmed_at` datetime(6) DEFAULT NULL,
  `completed_at` datetime(6) DEFAULT NULL,
  `cancel_by` varchar(16) DEFAULT NULL,
  `cancel_reason` varchar(200) DEFAULT NULL,
  `cancelled_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  KEY `idx_m04_buyer_created_id` (`buyer_id`,`created_at`,`id`),
  KEY `idx_m04_seller_created_id` (`seller_id`,`created_at`,`id`),
  KEY `idx_m04_item_status_id` (`item_id`,`status`,`id`),
  KEY `idx_m04_item_buyer_status` (`item_id`,`buyer_id`,`status`),
  KEY `idx_m04_status_appoint_id` (`status`,`appoint_time`,`id`),
  KEY `idx_m04_status_completed_id` (`status`,`completed_at`,`id`),
  KEY `idx_m04_seller_status_item` (`seller_id`,`status`,`item_id`),
  CONSTRAINT `fk_m04_order_buyer` FOREIGN KEY (`buyer_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_m04_order_item` FOREIGN KEY (`item_id`) REFERENCES `item` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_m04_order_seller` FOREIGN KEY (`seller_id`) REFERENCES `user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_m04_order_cancel_by` CHECK (((`cancel_by` is null) or (`cancel_by` in (_utf8mb4'buyer',_utf8mb4'seller',_utf8mb4'admin',_utf8mb4'system')))),
  CONSTRAINT `chk_m04_order_status` CHECK ((`status` in (_utf8mb4'pending_confirm',_utf8mb4'pending_trade',_utf8mb4'completed',_utf8mb4'rejected',_utf8mb4'cancelled')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `upload_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `owner_id` bigint NOT NULL,
  `usage` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `url` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_upload_url` (`url`),
  KEY `idx_upload_owner_usage` (`owner_id`,`usage`),
  CONSTRAINT `ck_upload_usage` CHECK ((`usage` in (_utf8mb4'item',_utf8mb4'review')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `email` varchar(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `nickname` varchar(64) NOT NULL,
  `avatar_url` varchar(512) DEFAULT NULL,
  `role` varchar(16) NOT NULL DEFAULT 'user',
  `status` varchar(16) NOT NULL DEFAULT 'active',
  `registered_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `bio` varchar(100) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `credit_score` int NOT NULL DEFAULT '100',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_m01_user_email` (`email`),
  CONSTRAINT `ck_m01_user_role` CHECK ((`role` in (_utf8mb4'user',_utf8mb4'admin'))),
  CONSTRAINT `ck_m01_user_status` CHECK ((`status` in (_utf8mb4'active',_utf8mb4'banned'))),
  CONSTRAINT `ck_user_credit` CHECK ((`credit_score` between 0 and 120))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user_block` (
  `blocker_id` bigint NOT NULL,
  `blocked_id` bigint NOT NULL,
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`blocker_id`,`blocked_id`),
  KEY `idx_m13_blocked_blocker` (`blocked_id`,`blocker_id`),
  CONSTRAINT `fk_m13_blocked` FOREIGN KEY (`blocked_id`) REFERENCES `user` (`id`),
  CONSTRAINT `fk_m13_blocker` FOREIGN KEY (`blocker_id`) REFERENCES `user` (`id`),
  CONSTRAINT `ck_m13_not_self` CHECK ((`blocker_id` <> `blocked_id`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user_notification` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `type` varchar(32) NOT NULL,
  `title` varchar(120) NOT NULL,
  `content` varchar(500) NOT NULL,
  `ref_type` varchar(32) NOT NULL,
  `ref_id` bigint NOT NULL,
  `is_read` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_m11_notification_ref` (`user_id`,`type`,`ref_id`),
  KEY `idx_m11_notification_page` (`user_id`,`id`),
  KEY `idx_m11_notification_unread` (`user_id`,`is_read`,`id`),
  CONSTRAINT `fk_m11_notification_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `wanted_post` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `buyer_id` bigint NOT NULL,
  `category_id` bigint NOT NULL,
  `condition_expectation` tinyint DEFAULT NULL,
  `title` varchar(40) NOT NULL,
  `max_price` decimal(12,2) NOT NULL,
  `description` text NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'open',
  `created_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `updated_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  CONSTRAINT `chk_wanted_post_status` CHECK ((`status` in (_utf8mb4'open',_utf8mb4'closed',_utf8mb4'off_shelf')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;



-- ---------- 版本登记表 ----------
CREATE TABLE IF NOT EXISTS `schema_version` (
  `version` varchar(64) NOT NULL,
  `applied_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT IGNORE INTO `schema_version` (`version`) VALUES ('V100__baseline_sprint2');
-- 以下版本的结构结果已包含在上面的建表语句里，登记后可避免 db-apply 重复执行
INSERT IGNORE INTO `schema_version` (`version`) VALUES
  ('V001__create_category_and_audit_log'),
  ('V010__m08_audit_log_detail'),
  ('V011__m10_ai_audit_record'),
  ('V013__m10_conversation_risk_delivery'),
  ('V014__m11_wanted_post'),
  ('V015__m09_credit_rules_v27'),
  ('V016__m09_credit_maintenance'),
  ('V017__m02_m03_item'),
  ('V018__m03_keyword_subscription'),
  ('V019__m11_wanted_condition_expectation');

SET FOREIGN_KEY_CHECKS = 1;
