-- ============================================================
-- 演示数据（只用于答辩/演示环境，不随主 compose 自动执行）
-- 用法：docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d
-- 幂等：INSERT IGNORE，已存在的主键不会重复插入
-- ============================================================
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

INSERT IGNORE INTO `user` (`id`, `email`, `nickname`, `avatar_url`, `role`, `status`, `registered_at`, `updated_at`, `bio`, `created_at`, `credit_score`) VALUES (1001,'buyer@mail.szpu.edu.cn','买家小林',NULL,'user','active','2026-12-23 21:16:57.118245','2026-12-23 21:16:57.118245','联调买家账号','2026-12-23 21:16:57.118245',100);
INSERT IGNORE INTO `user` (`id`, `email`, `nickname`, `avatar_url`, `role`, `status`, `registered_at`, `updated_at`, `bio`, `created_at`, `credit_score`) VALUES (1002,'seller@mail.szpu.edu.cn','卖家阿哲',NULL,'user','active','2026-12-23 21:16:57.118245','2026-12-23 21:16:57.118245','联调卖家账号','2026-12-23 21:16:57.118245',100);
INSERT IGNORE INTO `user` (`id`, `email`, `nickname`, `avatar_url`, `role`, `status`, `registered_at`, `updated_at`, `bio`, `created_at`, `credit_score`) VALUES (1003,'seller2@mail.szpu.edu.cn','卖家小夏',NULL,'user','active','2026-12-23 21:16:57.118245','2026-12-23 21:16:57.118245','联调卖家二号','2026-12-23 21:16:57.118245',100);
INSERT IGNORE INTO `user` (`id`, `email`, `nickname`, `avatar_url`, `role`, `status`, `registered_at`, `updated_at`, `bio`, `created_at`, `credit_score`) VALUES (1004,'admin@mail.szpu.edu.cn','平台管理员',NULL,'admin','active','2026-12-23 21:16:57.118245','2026-12-23 21:16:57.118245','联调管理员','2026-12-23 21:16:57.118245',100);
INSERT IGNORE INTO `user` (`id`, `email`, `nickname`, `avatar_url`, `role`, `status`, `registered_at`, `updated_at`, `bio`, `created_at`, `credit_score`) VALUES (1005,'demo-student-05@mail.szpu.edu.cn','demo-student-05',NULL,'user','active','2026-12-23 21:36:36.611923','2026-12-23 21:36:36.611923',NULL,'2026-12-23 21:36:36.614681',100);
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1001,1002,1,'高等数学 第七版 上下册',25.00,3,'笔记少量，无缺页，可单卖上册。','on_sale','approved',NULL,NULL,'2026-12-01 10:00:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1002,1002,2,'iPad 第 9 代 64G 深空灰',1200.00,2,'含原装充电器，电池健康 95%。','on_sale','approved',NULL,NULL,'2026-12-01 11:00:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1003,1002,2,'罗技 M590 静音鼠标',80.00,3,'功能正常，接收器齐全。','on_sale','approved',NULL,NULL,'2026-12-02 09:30:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1004,1003,3,'宿舍折叠小桌板',35.00,3,'桌面有轻微划痕，承重正常。','on_sale','approved',NULL,NULL,'2026-12-02 14:20:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1005,1003,3,'小米台灯 Pro',60.00,2,'买来闲置，包装在。','on_sale','pending',NULL,NULL,'2026-12-03 08:10:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1006,1003,4,'捷安特 ATX 山地车',650.00,4,'刹车、变速正常，需自提。','on_sale','approved',NULL,NULL,'2026-12-03 16:40:00.000000','2026-12-23 21:16:57.207542');
INSERT IGNORE INTO `item` (`id`, `seller_id`, `category_id`, `title`, `price`, `condition`, `description`, `status`, `audit_status`, `off_shelf_source`, `reject_reason`, `created_at`, `updated_at`) VALUES (1007,1002,5,'优衣库 羽绒服 M 码',199.00,2,'穿过两次，无污渍。','off_shelf','approved','seller',NULL,'2026-12-04 10:05:00.000000','2026-12-23 21:16:57.210730');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (1,1001,'/uploads/demo/1.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (2,1002,'/uploads/demo/2.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (3,1003,'/uploads/demo/3.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (4,1004,'/uploads/demo/4.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (5,1005,'/uploads/demo/5.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (6,1006,'/uploads/demo/6.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `item_image` (`id`, `item_id`, `url`, `sort_no`, `is_cover`, `created_at`) VALUES (7,1007,'/uploads/demo/7.jpg',0,1,'2026-12-23 21:16:57.213520');
INSERT IGNORE INTO `message` (`id`, `conversation_id`, `sender_id`, `content`, `created_at`, `msg_type`, `recipient_id`, `event_key`, `updated_at`) VALUES (1,1,1005,'可以搞黄吗\n','2026-12-24 20:33:27.836914','text',NULL,NULL,'2026-12-24 20:33:27.843331');
INSERT IGNORE INTO `message` (`id`, `conversation_id`, `sender_id`, `content`, `created_at`, `msg_type`, `recipient_id`, `event_key`, `updated_at`) VALUES (2,1,1005,'微信','2026-12-24 20:33:51.357495','text',NULL,NULL,'2026-12-24 20:33:51.358816');
INSERT IGNORE INTO `conversation` (`id`, `item_id`, `buyer_id`, `seller_id`, `item_title`, `buyer_read_id`, `seller_read_id`, `created_at`, `last_message_at`, `updated_at`) VALUES (1,1004,1005,1003,'宿舍折叠小桌板',0,0,'2026-12-24 20:22:31.554465','2026-12-24 20:33:51.357495','2026-12-24 20:33:51.359354');
INSERT IGNORE INTO `favorite` (`id`, `user_id`, `item_id`, `created_at`) VALUES (1,1001,1002,'2026-12-23 21:16:57.218356');
INSERT IGNORE INTO `favorite` (`id`, `user_id`, `item_id`, `created_at`) VALUES (2,1001,1006,'2026-12-23 21:16:57.218356');
INSERT IGNORE INTO `report` (`id`, `reporter_id`, `target_type`, `target_id`, `order_id`, `reason`, `description`, `status`, `resolution`, `created_at`, `updated_at`) VALUES (1,1003,'item',1001,NULL,'false_information','联调举报：商品描述与实物不符','pending',NULL,'2026-12-23 21:23:59.033636','2026-12-23 21:23:59.033636');
INSERT IGNORE INTO `report` (`id`, `reporter_id`, `target_type`, `target_id`, `order_id`, `reason`, `description`, `status`, `resolution`, `created_at`, `updated_at`) VALUES (2,1005,'user',1003,NULL,'prohibited_item','','pending',NULL,'2026-12-23 22:04:22.500087','2026-12-23 22:04:22.500087');
INSERT IGNORE INTO `report_guard` (`reporter_id`, `target_type`, `target_id`) VALUES (1003,'item',1001);
INSERT IGNORE INTO `report_guard` (`reporter_id`, `target_type`, `target_id`) VALUES (1005,'user',1003);

SET FOREIGN_KEY_CHECKS = 1;
