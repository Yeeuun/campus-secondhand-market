-- Synthetic fixtures for the empty campus_market_ce_1214 database only.
INSERT INTO `user` (id,email,nickname,role,status,registered_at,updated_at) VALUES
 (910001,'ce_admin@mail.szpu.edu.cn','CE test admin','admin','active',NOW(6),NOW(6)),
 (910002,'ce_buyer@mail.szpu.edu.cn','CE test buyer','user','active',NOW(6),NOW(6)),
 (910003,'ce_seller@mail.szpu.edu.cn','CE test seller','user','active',NOW(6),NOW(6)),
 (910004,'ce_banned@mail.szpu.edu.cn','CE banned seller','user','banned',NOW(6),NOW(6));
INSERT INTO category (id,parent_id,name,level,sort_order,enabled) VALUES (930001,NULL,'CE test category',1,0,TRUE);
INSERT INTO item (id,seller_id,category_id,title,price,`condition`,description,status,audit_status,off_shelf_source) VALUES
 (920001,910003,930001,'CE pending confirm',10,1,'fixture','on_sale','approved',NULL),
 (920002,910003,930001,'CE restore',10,1,'fixture','sold','approved',NULL),
 (920003,910003,930001,'CE unavailable',10,1,'fixture','off_shelf','rejected','admin'),
 (920004,910004,930001,'CE banned seller',10,1,'fixture','sold','approved',NULL),
 (920005,910003,930001,'CE completed',10,1,'fixture','sold','approved',NULL),
 (920006,910003,930001,'CE audit rollback',10,1,'fixture','sold','approved',NULL),
 (920007,910003,930001,'CE notice rollback',10,1,'fixture','sold','approved',NULL),
 (920008,910003,930001,'CE missing image',10,1,'fixture','sold','approved',NULL),
 (920009,910003,930001,'CE rejected',10,1,'fixture','sold','approved',NULL),
 (920010,910003,930001,'CE cancelled',10,1,'fixture','sold','approved',NULL);
INSERT INTO item_image (item_id,url,sort_no,is_cover)
 SELECT id,'/uploads/ce-test.png',0,1 FROM item WHERE id<>920008;
INSERT INTO trade_order
 (id,item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,completed_at,cancel_by)
 SELECT id+30000,id,title,price,'/uploads/ce-test.png',910002,seller_id,
 CASE id WHEN 920001 THEN 'pending_confirm' WHEN 920005 THEN 'completed' WHEN 920009 THEN 'rejected' WHEN 920010 THEN 'cancelled' ELSE 'pending_trade' END,
 DATE_ADD(NOW(),INTERVAL 1 DAY),'CE test location',IF(id=920005,NOW(),NULL),IF(id=920010,'system',NULL)
 FROM item;
