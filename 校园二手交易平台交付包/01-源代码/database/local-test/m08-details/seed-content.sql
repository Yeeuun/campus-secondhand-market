-- Synthetic moderation samples for campus_market_ce_1214 only. Re-running preserves decisions.
SET NAMES utf8mb4;
START TRANSACTION;
SET @seller=(SELECT id FROM `user` WHERE email='e_seller_check@mail.szpu.edu.cn');
SET @buyer=(SELECT id FROM `user` WHERE email='e_buyer_check@mail.szpu.edu.cn');
SET @category=(SELECT id FROM category WHERE name='图文核对测试' LIMIT 1);
SET @item=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 已售历史教材' LIMIT 1);
SET @order=(SELECT id FROM trade_order WHERE item_id=@item AND status='completed' LIMIT 1);
INSERT INTO review(order_id,item_id,from_user_id,to_user_id,level,content,images,is_auto_good,created_at,is_hidden,updated_at)
SELECT @order,@item,@buyer,@seller,'good','[E验收] 正常评价：教材描述准确，交易顺利。',JSON_ARRAY(),FALSE,NOW(6),FALSE,NOW(6)
WHERE @order IS NOT NULL AND NOT EXISTS (SELECT 1 FROM review WHERE order_id=@order AND from_user_id=@buyer);
INSERT INTO review(order_id,item_id,from_user_id,to_user_id,level,content,images,is_auto_good,created_at,is_hidden,updated_at)
SELECT @order,@item,@seller,@buyer,'bad','[E验收] 待核查评价：含恶意攻击内容的合成示例。',JSON_ARRAY(),FALSE,NOW(6),FALSE,NOW(6)
WHERE @order IS NOT NULL AND NOT EXISTS (SELECT 1 FROM review WHERE order_id=@order AND from_user_id=@seller);
INSERT INTO wanted_post(buyer_id,category_id,title,max_price,description,status)
SELECT @buyer,@category,s.title,s.price,s.description,s.status FROM (
 SELECT '[E验收] 求购教材' title,20.00 price,'合成求购数据：希望面交二手教材。' description,'open' status
 UNION ALL SELECT '[E验收] 违规求购',100.00,'合成求购数据：用于检查管理员强制关闭与审计。','open'
 UNION ALL SELECT '[E验收] 已关闭求购',30.00,'合成求购数据：发布者自行关闭的历史记录。','closed'
) s WHERE @buyer IS NOT NULL AND @category IS NOT NULL
AND NOT EXISTS (SELECT 1 FROM wanted_post w WHERE w.buyer_id=@buyer AND w.title=s.title);
COMMIT;
SELECT id,content,is_hidden FROM review WHERE content LIKE '[E验收]%';
SELECT id,title,status FROM wanted_post WHERE title LIKE '[E验收]%';
