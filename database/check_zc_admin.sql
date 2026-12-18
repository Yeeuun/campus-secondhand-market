-- MySQL 8, read only. ZC 7f543ff drafts V001-V005 + E V001.
-- Missing columns first. Also review types, defaults and nullability.
WITH expected AS (
    SELECT 'user' AS tbl, 'id email nickname avatar_url role status registered_at updated_at bio created_at' AS cols
    UNION ALL SELECT 'email_verification_code', 'email code_digest expires_at sent_at failures consumed created_at updated_at'
    UNION ALL SELECT 'conversation', 'id item_id buyer_id seller_id item_title buyer_read_id seller_read_id created_at last_message_at updated_at'
    UNION ALL SELECT 'message', 'id conversation_id sender_id content created_at msg_type recipient_id event_key updated_at'
    UNION ALL SELECT 'category', 'id parent_id parent_scope name level sort_order enabled created_at updated_at'
    UNION ALL SELECT 'audit_log', 'id actor_id target_type target_id action reason created_at'
)
SELECT e.tbl, j.col, IF(c.COLUMN_NAME IS NULL, 'MISSING', 'PRESENT') AS field_state,
       c.COLUMN_TYPE, c.IS_NULLABLE, c.COLUMN_DEFAULT, c.EXTRA
FROM expected e
JOIN JSON_TABLE(CONCAT('["', REPLACE(e.cols, ' ', '","'), '"]'),
                '$[*]' COLUMNS (col VARCHAR(64) PATH '$')) j ON TRUE
LEFT JOIN information_schema.COLUMNS c
  ON c.TABLE_SCHEMA = 'campus_market' AND c.TABLE_NAME = e.tbl AND c.COLUMN_NAME = j.col
ORDER BY field_state, e.tbl, j.col;

SELECT COUNT(*) AS total_users,
       COUNT(CASE WHEN role = 'admin' AND status = 'active' THEN 1 END) AS active_admins
FROM campus_market.`user`;
