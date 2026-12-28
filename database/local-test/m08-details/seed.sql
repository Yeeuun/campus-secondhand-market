-- Local synthetic data only: execute against campus_market_ce_1214 after its migrations.
-- Re-running adds no duplicate fixtures and preserves decisions made during manual checks.
SET NAMES utf8mb4;
START TRANSACTION;
INSERT INTO `user`(email,nickname,role,status,registered_at,updated_at)
SELECT 'e_admin_check@mail.szpu.edu.cn','E管理员验收','admin','active',NOW(6),NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE email='e_admin_check@mail.szpu.edu.cn');
INSERT INTO `user`(email,nickname,role,status,registered_at,updated_at)
SELECT 'e_seller_check@mail.szpu.edu.cn','E验收卖家','user','active',NOW(6),NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE email='e_seller_check@mail.szpu.edu.cn');
INSERT INTO `user`(email,nickname,role,status,registered_at,updated_at)
SELECT 'e_buyer_check@mail.szpu.edu.cn','E验收买家','user','active',NOW(6),NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE email='e_buyer_check@mail.szpu.edu.cn');
INSERT INTO `user`(email,nickname,role,status,registered_at,updated_at)
SELECT 'e_reported_check@mail.szpu.edu.cn','E验收被举报用户','user','active',NOW(6),NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE email='e_reported_check@mail.szpu.edu.cn');
SET @admin=(SELECT id FROM `user` WHERE email='e_admin_check@mail.szpu.edu.cn');
SET @seller=(SELECT id FROM `user` WHERE email='e_seller_check@mail.szpu.edu.cn');
SET @buyer=(SELECT id FROM `user` WHERE email='e_buyer_check@mail.szpu.edu.cn');
SET @reported=(SELECT id FROM `user` WHERE email='e_reported_check@mail.szpu.edu.cn');
INSERT INTO category(name,level,sort_order,enabled)
SELECT 'E管理员验收',1,0,TRUE WHERE NOT EXISTS (SELECT 1 FROM category WHERE name='E管理员验收' AND parent_id IS NULL);
SET @parent=(SELECT id FROM category WHERE name='E管理员验收' AND parent_id IS NULL LIMIT 1);
INSERT INTO category(parent_id,name,level,sort_order,enabled)
SELECT @parent,'图文核对测试',2,0,TRUE WHERE NOT EXISTS (SELECT 1 FROM category WHERE parent_id=@parent AND name='图文核对测试');
SET @category=(SELECT id FROM category WHERE parent_id=@parent AND name='图文核对测试' LIMIT 1);
INSERT INTO item(seller_id,category_id,title,price,`condition`,description,status,audit_status,off_shelf_source,reject_reason)
SELECT @seller,@category,s.title,s.price,2,s.description,s.status,s.audit_status,s.source,s.reason
FROM (
 SELECT '[E验收] 待审核教材双图' title,18.00 price,'本条用于核对完整描述和两张商品图片。\n教材封面和内页均有测试图片；第三章有少量笔记，页码完整。\n面交地点：图书馆一楼。这是合成验收数据。' description,'on_sale' status,'pending' audit_status,NULL source,NULL reason
 UNION ALL SELECT '[E验收] 图文不符耳机',35.00,'标题为耳机，图片故意使用笔记本电脑示意图，用于检查图文不符的下架流程。仅为合成测试数据。','on_sale','pending',NULL,NULL
 UNION ALL SELECT '[E验收] 已通过笔记本',650.00,'已通过审核的合成商品，用于检查已处理商品仍可查看完整详情。','on_sale','approved',NULL,NULL
 UNION ALL SELECT '[E验收] 已下架充电宝',25.00,'已由管理员下架的合成商品，用于检查下架商品的详情权限与历史理由。','off_shelf','rejected','admin','预制验收记录：商品信息存在违规内容，已强制下架。'
 UNION ALL SELECT '[E验收] 已售历史教材',12.00,'交易已完成，用于检查管理员查看已售商品详情。','sold','approved',NULL,NULL
 UNION ALL SELECT '[E验收] 订单举报台灯',30.00,'已确认订单并等待面交，用于检查举报关联订单和商品详情。','sold','approved',NULL,NULL
) s
WHERE NOT EXISTS (SELECT 1 FROM item i WHERE i.seller_id=@seller AND i.title=s.title);
SET @book=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 待审核教材双图');
SET @mismatch=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 图文不符耳机');
SET @approved=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 已通过笔记本');
SET @removed=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 已下架充电宝');
SET @sold=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 已售历史教材');
SET @lamp=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 订单举报台灯');
INSERT INTO item_image(item_id,url,sort_no,is_cover)
SELECT i.id,CASE WHEN i.id IN (@book,@sold) THEN '/uploads/eadmin_book_front.png' WHEN i.id IN (@mismatch,@approved) THEN '/uploads/eadmin_laptop.png' ELSE '/uploads/eadmin_lamp.png' END,0,1
FROM item i WHERE i.id IN (@book,@mismatch,@approved,@removed,@sold,@lamp)
AND NOT EXISTS (SELECT 1 FROM item_image im WHERE im.item_id=i.id);
INSERT INTO item_image(item_id,url,sort_no,is_cover)
SELECT @book,'/uploads/eadmin_book_inside.png',1,0
WHERE NOT EXISTS (SELECT 1 FROM item_image WHERE item_id=@book AND sort_no=1);
INSERT INTO trade_order(item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,agreed_at,completed_at)
SELECT i.id,i.title,i.price,im.url,@buyer,@seller,IF(i.id=@sold,'completed','pending_trade'),DATE_ADD(NOW(),INTERVAL 2 DAY),'E验收：图书馆一楼',NOW(),IF(i.id=@sold,NOW(),NULL)
FROM item i JOIN item_image im ON im.item_id=i.id AND im.is_cover=1
WHERE i.id IN (@sold,@lamp) AND NOT EXISTS (SELECT 1 FROM trade_order o WHERE o.item_id=i.id);
SET @order=(SELECT id FROM trade_order WHERE item_id=@lamp LIMIT 1);
INSERT INTO report(reporter_id,target_type,target_id,order_id,reason,description,status,resolution,created_at,updated_at)
SELECT @buyer,s.type,s.target,s.order_id,s.reason,s.description,s.status,s.resolution,NOW(6),NOW(6)
FROM (
 SELECT 'item' type,@mismatch target,NULL order_id,'false_information' reason,'[E验收] 商品图文不符：标题是耳机，但图片是笔记本电脑。请查看完整商品描述和图片后判断。' description,'pending' status,NULL resolution
 UNION ALL SELECT 'user',@reported,NULL,'harassment','[E验收] 用户举报：模拟反复发送骚扰信息。用于核对被举报用户昵称、状态以及封禁入口。','pending',NULL
 UNION ALL SELECT 'order',@order,@order,'trade_dispute','[E验收] 订单举报：模拟双方对约定交易存在争议，用于核对订单状态、买卖双方和关联商品。','pending',NULL
 UNION ALL SELECT 'item',@removed,NULL,'other','[E验收] 已成立历史举报：检查处置理由和下架商品详情能否回看。','processed','force_off_shelf_item; 预制验收记录：已核实商品违规并强制下架。'
 UNION ALL SELECT 'item',@approved,NULL,'false_information','[E验收] 已驳回历史举报：检查处理结果以及已通过商品详情能否回看。','rejected','举报不成立；预制验收记录：商品图文一致，证据不足。'
) s
WHERE NOT EXISTS (SELECT 1 FROM report r WHERE r.reporter_id=@buyer AND r.target_type=s.type AND r.target_id=s.target AND r.description=s.description);
-- Use the exact fixture marker rather than relying on mutable processing state.
SET @resolved=(SELECT id FROM report WHERE reporter_id=@buyer AND target_type='item' AND target_id=@removed AND description LIKE '[E验收]%' LIMIT 1);
INSERT INTO credit_score_log(user_id,delta,balance,requested_delta,reason_type,source_type,ref_id,is_void,created_at,updated_at)
SELECT @seller,-10,90,-10,'violation_penalty','report',@resolved,FALSE,NOW(6),NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM credit_score_log WHERE source_type='report' AND ref_id=@resolved);
SET @new_credit=ROW_COUNT();
UPDATE `user` SET credit_score=90 WHERE id=@seller AND @new_credit=1;
INSERT INTO audit_log(actor_id,target_type,target_id,action,reason,created_at)
SELECT @admin,'report',@resolved,'REPORT_UPHELD','[E验收] 预制历史处置记录：举报成立，违规商品已下架。',NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM audit_log WHERE actor_id=@admin AND target_type='report' AND target_id=@resolved);
COMMIT;
SELECT id,email,nickname,role,status FROM `user` WHERE id IN (@admin,@seller,@buyer,@reported);
SELECT id,title,status,audit_status FROM item WHERE seller_id=@seller ORDER BY id;
SELECT id,target_type,target_id,status FROM report WHERE reporter_id=@buyer ORDER BY id;
