-- ============================================================
-- 必需配置数据（每次新建库自动执行，幂等：重复执行只更新不重复插入）
-- 内容：商品分类字典、平台管理员账号
-- 注意：登录走邮箱验证码，user 表没有密码字段，所以这里不需要密码哈希
-- ============================================================
SET NAMES utf8mb4;

-- ---------- 商品分类（一级 6 条） ----------
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (1,NULL,'教材书籍',1,1,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (2,NULL,'数码电子',1,2,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (3,NULL,'生活用品',1,3,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (4,NULL,'交通工具',1,4,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (5,NULL,'服饰鞋包',1,5,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);
INSERT INTO `category` (`id`, `parent_id`, `name`, `level`, `sort_order`, `enabled`, `created_at`, `updated_at`) VALUES (6,NULL,'运动户外',1,6,1,'2026-12-23 21:16:57','2026-12-23 21:16:57') ON DUPLICATE KEY UPDATE `name`=VALUES(`name`), `level`=VALUES(`level`), `sort_order`=VALUES(`sort_order`), `enabled`=VALUES(`enabled`);

-- ---------- 平台管理员账号 ----------
INSERT INTO `user` (`id`,`email`,`nickname`,`avatar_url`,`role`,`status`,`registered_at`,`updated_at`,`bio`,`created_at`,`credit_score`)
VALUES (1004,'admin@mail.szpu.edu.cn','平台管理员',NULL,'admin','active',CURRENT_TIMESTAMP(6),CURRENT_TIMESTAMP(6),NULL,CURRENT_TIMESTAMP(6),100)
ON DUPLICATE KEY UPDATE `email`=VALUES(`email`), `nickname`=VALUES(`nickname`), `role`=VALUES(`role`), `status`=VALUES(`status`);
