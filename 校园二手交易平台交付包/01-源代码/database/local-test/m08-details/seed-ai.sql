-- Synthetic AI queue examples for the isolated E admin acceptance database only.
-- These are hand-authored examples, not model results. Re-running preserves reviews.
SET NAMES utf8mb4;
START TRANSACTION;
SET @seller=(SELECT id FROM `user` WHERE email='e_seller_check@mail.szpu.edu.cn');
SET @buyer=(SELECT id FROM `user` WHERE email='e_buyer_check@mail.szpu.edu.cn');
SET @book=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 待审核教材双图' LIMIT 1);
SET @mismatch=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 图文不符耳机' LIMIT 1);
SET @approved=(SELECT id FROM item WHERE seller_id=@seller AND title='[E验收] 已通过笔记本' LIMIT 1);
SET @report=(SELECT id FROM report WHERE reporter_id=@buyer AND target_type='item' AND target_id=@mismatch AND description LIKE '[E验收]%' LIMIT 1);
SET @user_report=(SELECT id FROM report WHERE reporter_id=@buyer AND target_type='user' AND description LIKE '[E验收]%' LIMIT 1);
INSERT INTO ai_audit_record(target_type,target_id,source_key,risk_level,risk_points,summary,suggestion,status,created_at,updated_at)
SELECT s.target_type,s.target_id,s.source_key,s.risk_level,s.risk_points,s.summary,s.suggestion,s.status,NOW(6),NOW(6)
FROM (
 SELECT 'item' target_type,@book target_id,'e-admin-synthetic-book' source_key,'low' risk_level,'' risk_points,'[E验收合成] 教材图文核查示例；请人工确认。' summary,'approve_item' suggestion,'success' status
 UNION ALL SELECT 'item',@mismatch,'e-admin-synthetic-mismatch','high','标题与图片不符','[E验收合成] 耳机标题与电脑示意图不符；请查看商品原图。','manual_review','success'
 UNION ALL SELECT 'item',@approved,'e-admin-synthetic-approved',NULL,NULL,'[E验收合成] 模拟预审超时，需人工核查已在售商品。','manual_review','degraded'
 UNION ALL SELECT 'report',@report,'e-admin-synthetic-item-report','medium','举报指出图文不符','[E验收合成] 请核对举报说明及当前商品图文。','review_report','success'
 UNION ALL SELECT 'report',@user_report,'e-admin-synthetic-user-report',NULL,NULL,'[E验收合成] 模拟举报预审失败，待人工复核。','manual_review','degraded'
) s
WHERE s.target_id IS NOT NULL AND NOT EXISTS (
 SELECT 1 FROM ai_audit_record r WHERE r.target_type=s.target_type AND r.target_id=s.target_id AND r.source_key=s.source_key
);
INSERT INTO ai_audit_record(target_type,target_id,source_key,risk_level,risk_points,summary,suggestion,status,created_at,updated_at)
SELECT 'item',@mismatch,'e-admin-synthetic-mismatch-previous','low','',
 '[E验收合成] 历史样例，仅用于检查同一商品的多次审核记录。','approve_item','success',
 DATE_SUB(NOW(6),INTERVAL 1 DAY),DATE_SUB(NOW(6),INTERVAL 1 DAY)
WHERE @mismatch IS NOT NULL AND NOT EXISTS (
 SELECT 1 FROM ai_audit_record WHERE target_type='item' AND target_id=@mismatch AND source_key='e-admin-synthetic-mismatch-previous'
);
COMMIT;
SELECT id,target_type,target_id,risk_level,status,summary FROM ai_audit_record WHERE source_key LIKE 'e-admin-synthetic-%' ORDER BY id;
