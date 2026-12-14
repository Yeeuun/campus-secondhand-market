-- 本地草案：正式迁移编号待团队确认；请先备份并确认仅执行一次。
ALTER TABLE message
    MODIFY sender_id BIGINT NULL,
    ADD COLUMN msg_type VARCHAR(20) NOT NULL DEFAULT 'text',
    ADD COLUMN recipient_id BIGINT NULL,
    ADD COLUMN event_key VARCHAR(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
    ADD CONSTRAINT uq_message_event_key UNIQUE (event_key),
    ADD CONSTRAINT ck_message_type CHECK ((msg_type = 'text' AND sender_id IS NOT NULL AND recipient_id IS NULL AND event_key IS NULL) OR (msg_type = 'system_notice' AND sender_id IS NULL AND recipient_id IS NOT NULL AND event_key IS NOT NULL));
