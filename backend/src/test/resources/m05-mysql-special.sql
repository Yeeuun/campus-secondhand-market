-- Run with mysql --login-path=campus-test --database=campus_market_cross_test.
-- All writes are guarded by DATABASE() and rolled back in this connection.
SET @db_ok = DATABASE() = 'campus_market_cross_test';
SELECT MAX(id) INTO @conversation FROM conversation
 WHERE @db_ok AND item_title LIKE 'M05 audit %';
SET @source = CONCAT('special:', UUID());
START TRANSACTION;
SELECT buyer_id, seller_id INTO @buyer, @seller FROM conversation
 WHERE @db_ok AND id = @conversation FOR UPDATE;
INSERT INTO message(conversation_id,sender_id,content,created_at)
 SELECT @conversation,@buyer,'M05 synthetic rollback probe',NOW(6)
 WHERE @db_ok AND @conversation IS NOT NULL AND @buyer IS NOT NULL;
SET @message = IF(ROW_COUNT() = 1, LAST_INSERT_ID(), NULL);
SET @risk = CONCAT('m05-risk:m05:',@conversation,':',@message);
INSERT INTO ai_audit_record(target_type,target_id,source_key,status,summary)
 SELECT 'conversation',@conversation,@source,'success','[姓名已脱敏] [邮箱已脱敏] [电话已脱敏] [凭证已脱敏]'
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
INSERT INTO ai_audit_record(target_type,target_id,source_key,status,summary)
 SELECT 'conversation',@conversation,@source,'success','[已脱敏]'
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
INSERT INTO message(conversation_id,sender_id,recipient_id,event_key,msg_type,content,created_at)
 SELECT @conversation,NULL,@buyer,CONCAT(@risk,':',@buyer),'system_notice','M05 synthetic notice',NOW(6)
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
INSERT INTO message(conversation_id,sender_id,recipient_id,event_key,msg_type,content,created_at)
 SELECT @conversation,NULL,@seller,CONCAT(@risk,':',@seller),'system_notice','M05 synthetic notice',NOW(6)
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
INSERT INTO message(conversation_id,sender_id,recipient_id,event_key,msg_type,content,created_at)
 SELECT @conversation,NULL,@buyer,CONCAT(@risk,':',@buyer),'system_notice','M05 synthetic notice',NOW(6)
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
INSERT INTO message(conversation_id,sender_id,recipient_id,event_key,msg_type,content,created_at)
 SELECT @conversation,NULL,@seller,CONCAT(@risk,':',@seller),'system_notice','M05 synthetic notice',NOW(6)
 WHERE @db_ok AND @message IS NOT NULL
 ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id);
SELECT 'database_and_fixture' AS check_name, IF(@db_ok AND @message IS NOT NULL,'PASS','FAIL') AS result;
SELECT 'audit_unique' AS check_name, IF(COUNT(*)=1,'PASS','FAIL') AS result
 FROM ai_audit_record WHERE target_type='conversation' AND target_id=@conversation AND source_key=@source;
SELECT 'notice_unique' AS check_name, IF(COUNT(*)=2,'PASS','FAIL') AS result
 FROM message WHERE conversation_id=@conversation AND event_key IN (CONCAT(@risk,':',@buyer),CONCAT(@risk,':',@seller));
ROLLBACK;
SELECT 'rollback_audit' AS check_name, IF(@message IS NOT NULL AND COUNT(*)=0,'PASS','FAIL') AS result
 FROM ai_audit_record WHERE target_type='conversation' AND target_id=@conversation AND source_key=@source;
SELECT 'rollback_messages' AS check_name, IF(@message IS NOT NULL AND COUNT(*)=0,'PASS','FAIL') AS result
 FROM message WHERE id=@message OR event_key IN (CONCAT(@risk,':',@buyer),CONCAT(@risk,':',@seller));
