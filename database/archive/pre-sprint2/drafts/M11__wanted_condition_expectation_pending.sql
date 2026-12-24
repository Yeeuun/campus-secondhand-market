-- 待团队统一确认正式迁移编号后并入主迁移序列。
-- V2.6 AC-11-1：求购信息支持填写成色期望；历史数据保持 NULL（不限成色）。
ALTER TABLE wanted_post ADD COLUMN condition_expectation TINYINT NULL AFTER category_id;