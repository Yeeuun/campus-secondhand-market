-- Requires the M09 credit table (draft V010 or equivalent local setup) to exist.
-- Safe when the original CHECK is absent, and safe to retry. No score/delta/balance changes.
SET @m09_drop_check = IF(EXISTS(
 SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
 WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME='credit_score_log'
   AND CONSTRAINT_NAME='ck_credit_reason' AND CONSTRAINT_TYPE='CHECK'
), 'ALTER TABLE credit_score_log DROP CHECK ck_credit_reason', 'SELECT 1');
PREPARE m09_drop_statement FROM @m09_drop_check;
EXECUTE m09_drop_statement;
DEALLOCATE PREPARE m09_drop_statement;
UPDATE credit_score_log SET reason_type = CASE reason_type
    WHEN 'auto_review' THEN 'review'
    WHEN 'no_show' THEN 'no_show_penalty'
    WHEN 'violation' THEN 'violation_penalty'
    WHEN 'hidden_recalculation' THEN 'review_hidden_recalc'
    ELSE reason_type END;
ALTER TABLE credit_score_log ADD CONSTRAINT ck_credit_reason CHECK
    (reason_type IN ('review','no_show_penalty','violation_penalty','review_hidden_recalc'));
