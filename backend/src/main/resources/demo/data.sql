INSERT INTO `user`(id,nickname,status) SELECT 1,'买家小林','active' WHERE NOT EXISTS(SELECT 1 FROM `user` WHERE id=1);
INSERT INTO `user`(id,nickname,status) SELECT 2,'卖家小陈','active' WHERE NOT EXISTS(SELECT 1 FROM `user` WHERE id=2);
INSERT INTO `user`(id,nickname,status) SELECT 3,'其他同学','active' WHERE NOT EXISTS(SELECT 1 FROM `user` WHERE id=3);
INSERT INTO `user`(id,nickname,status) SELECT 4,'信誉治理演示管理员','active' WHERE NOT EXISTS(SELECT 1 FROM `user` WHERE id=4);
INSERT INTO demo_credit_admin(user_id) SELECT 4 WHERE NOT EXISTS(SELECT 1 FROM demo_credit_admin WHERE user_id=4);
INSERT INTO item(id,seller_id) SELECT 10,2 WHERE NOT EXISTS(SELECT 1 FROM item WHERE id=10);
INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,completed_at)
 SELECT 100,10,1,2,'completed',CURRENT_TIMESTAMP WHERE NOT EXISTS(SELECT 1 FROM trade_order WHERE id=100);
INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,completed_at)
 SELECT 101,10,1,2,'pending_trade',NULL WHERE NOT EXISTS(SELECT 1 FROM trade_order WHERE id=101);
INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,completed_at)
 SELECT 102,10,1,2,'completed',DATEADD('DAY',-8,CURRENT_TIMESTAMP) WHERE NOT EXISTS(SELECT 1 FROM trade_order WHERE id=102);
