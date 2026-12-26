-- Run with the existing local database administrator after initializing the disposable schema.
-- Binary-logged MySQL installations may require this account for CREATE TRIGGER.
USE campus_market_ce_1214;
CREATE TRIGGER ce_fail_second_notice BEFORE INSERT ON message FOR EACH ROW
 SET NEW.content=IF(NEW.event_key='order:950007:ADMIN_CANCELLED:910003',NULL,NEW.content);
CREATE TRIGGER ce_fail_audit BEFORE INSERT ON audit_log FOR EACH ROW
 SET NEW.reason=IF(NEW.reason='ce-audit-failure',NULL,NEW.reason);
