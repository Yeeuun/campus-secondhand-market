-- 本地草案，编号待团队确认。先备份、核对当前表结构，仅执行一次。
-- user 注册时间准确；其他历史更新时间无法重建，按现有时间近似，空值使用迁移时刻。
ALTER TABLE `user` ADD COLUMN created_at DATETIME(6) NULL;
UPDATE `user` SET created_at=registered_at WHERE created_at IS NULL;
ALTER TABLE `user` MODIFY created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
ALTER TABLE email_verification_code ADD COLUMN created_at DATETIME(6) NULL, ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE email_verification_code SET created_at=COALESCE(sent_at,CURRENT_TIMESTAMP(6)), updated_at=COALESCE(sent_at,CURRENT_TIMESTAMP(6));
ALTER TABLE email_verification_code MODIFY created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE conversation ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE conversation SET updated_at=last_message_at WHERE updated_at IS NULL;
ALTER TABLE conversation MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE message ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE message SET updated_at=created_at WHERE updated_at IS NULL;
ALTER TABLE message MODIFY updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
