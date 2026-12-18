-- 本机演示数据（可重复执行），不属于迁移脚本，不要提交为共享基线。
-- 归属：M02/M03（B）。只写入 item、item_image、favorite 三张自有表。
-- 前置：A 的 user 与 E 的 category 由对应模块提供；本脚本不写入他人的表。
--       若分类尚未就绪，商品仍可发布（分类校验在 E 提供 CategoryQueryPort 后才启用），
--       详情页 categoryName 为空，前端显示“未分类”。

INSERT IGNORE INTO item
  (id, seller_id, category_id, title, price, `condition`, description, status, audit_status, created_at)
VALUES
  (1001, 1002, 1, '高等数学 第七版 上下册', 25.00, 3, '笔记少量，无缺页，可单卖上册。', 'on_sale', 'approved', '2026-12-01 10:00:00'),
  (1002, 1002, 2, 'iPad 第 9 代 64G 深空灰', 1200.00, 2, '含原装充电器，电池健康 95%。', 'on_sale', 'approved', '2026-12-01 11:00:00'),
  (1003, 1002, 2, '罗技 M590 静音鼠标', 80.00, 3, '功能正常，接收器齐全。', 'on_sale', 'approved', '2026-12-02 09:30:00'),
  (1004, 1003, 3, '宿舍折叠小桌板', 35.00, 3, '桌面有轻微划痕，承重正常。', 'on_sale', 'approved', '2026-12-02 14:20:00'),
  (1005, 1003, 3, '小米台灯 Pro', 60.00, 2, '买来闲置，包装在。', 'on_sale', 'pending', '2026-12-03 08:10:00'),
  (1006, 1003, 4, '捷安特 ATX 山地车', 650.00, 4, '刹车、变速正常，需自提。', 'on_sale', 'approved', '2026-12-03 16:40:00'),
  (1007, 1002, 5, '优衣库 羽绒服 M 码', 199.00, 2, '穿过两次，无污渍。', 'off_shelf', 'approved', '2026-12-04 10:05:00');

UPDATE item SET status = 'off_shelf', off_shelf_source = 'seller' WHERE id = 1007;

INSERT IGNORE INTO item_image (id, item_id, url, sort_no, is_cover) VALUES
  (1, 1001, '/uploads/demo/1.jpg', 0, 1),
  (2, 1002, '/uploads/demo/2.jpg', 0, 1),
  (3, 1003, '/uploads/demo/3.jpg', 0, 1),
  (4, 1004, '/uploads/demo/4.jpg', 0, 1),
  (5, 1005, '/uploads/demo/5.jpg', 0, 1),
  (6, 1006, '/uploads/demo/6.jpg', 0, 1),
  (7, 1007, '/uploads/demo/7.jpg', 0, 1);

INSERT IGNORE INTO favorite (id, user_id, item_id) VALUES
  (1, 1001, 1002),
  (2, 1001, 1006);
