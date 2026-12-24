-- Requires the M09 credit table (draft V010 or equivalent local setup) to exist.
-- Run once before deploying the V2.7 application. No score/delta/balance changes.
ALTER TABLE credit_score_log DROP CHECK ck_credit_reason;
UPDATE credit_score_log SET reason_type = CASE reason_type
    WHEN 'auto_review' THEN 'review'
    WHEN 'no_show' THEN 'no_show_penalty'
    WHEN 'violation' THEN 'violation_penalty'
    WHEN 'hidden_recalculation' THEN 'review_hidden_recalc'
    ELSE reason_type END;
ALTER TABLE credit_score_log ADD CONSTRAINT ck_credit_reason CHECK
    (reason_type IN ('review','no_show_penalty','violation_penalty','review_hidden_recalc'));
