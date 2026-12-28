-- 版本：V018（团队统一号段，2026-12-24 由 PO 批准顺延；原 drafts/V012__m03_keyword_subscription.sql；
--       V015/V016 已被 C、D 的 M09 迁移占用，B 从 V017 起顺延）
-- 所属模块：M03 检索与收藏（B）—— 关键词订阅
-- 用途：保存用户订阅的商品关键词及可选过滤条件（分类、最高价、启用状态），
--       供商品首次发布时做本地关键词匹配并调用 M11 通知服务。
-- 边界：user_id 逻辑引用 M01 的 user.id、category_id 逻辑引用 M08 的 category.id，
--       不建物理外键；跨模块只通过 Service 契约调用。
-- 字段依据：SRS V2.6 第 5 章；每用户最多 10 个关键词由服务层校验，表上同时保留唯一键防并发重复。
-- 精度：时间字段统一 DATETIME(6)，与既有迁移一致。
-- 执行：本脚本必须在 V017（item 建表）之后执行；建表使用 IF NOT EXISTS，兼容旧 drafts 环境。
-- 回滚：DROP TABLE keyword_subscription;

CREATE TABLE IF NOT EXISTS keyword_subscription (
  id          BIGINT         NOT NULL AUTO_INCREMENT,
  user_id     BIGINT         NOT NULL COMMENT '订阅用户，逻辑引用 A 的 user.id',
  keyword     VARCHAR(30)    NOT NULL COMMENT '订阅关键词，最长 30 字',
  category_id BIGINT         NULL COMMENT '可选分类过滤，逻辑引用 E 的 category.id',
  max_price   DECIMAL(10, 2) NULL COMMENT '可选最高价过滤（含）',
  enabled     TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
  created_at  DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at  DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_keyword (user_id, keyword),
  KEY idx_enabled_category_price (enabled, category_id, max_price),
  KEY idx_user_created (user_id, created_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品关键词订阅';