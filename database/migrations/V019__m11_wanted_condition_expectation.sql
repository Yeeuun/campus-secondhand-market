-- 版本：V019（团队统一号段，2026-12-24 由 PO 批准顺延；原 drafts/M11__wanted_condition_expectation_pending.sql；
--       V015/V016 已被 C、D 的 M09 迁移占用）
-- 所属模块：M11 求购（B）
-- 用途：SRS V2.6 AC-11-1 求购信息支持填写成色期望；历史数据保持 NULL（不限成色）。
-- 边界：不修改已执行的 V014，只在 wanted_post 上补列；wanted_post 由 V014 创建。
-- 幂等：MySQL 8 的 ADD COLUMN 不支持 IF NOT EXISTS，这里用 information_schema 判断后再执行，
--       空库与「已手动跑过 drafts 补列」的环境都可以重复执行而不报错。
-- 执行：必须在 V014 之后执行。
-- 回滚：ALTER TABLE wanted_post DROP COLUMN condition_expectation;

SET @has_column := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'wanted_post'
    AND COLUMN_NAME = 'condition_expectation'
);

SET @ddl := IF(@has_column = 0,
  'ALTER TABLE wanted_post ADD COLUMN condition_expectation TINYINT NULL COMMENT ''成色期望：1 全新 / 2 几乎全新 / 3 轻微使用痕迹 / 4 明显使用痕迹，NULL 表示不限'' AFTER category_id',
  'DO 0');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;