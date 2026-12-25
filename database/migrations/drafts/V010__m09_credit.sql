-- M09 / MySQL 8.0+. Apply once after M01 and V008 and M01's user table exist.
-- Pause review/penalty writes, apply, wire Service adapters, then run CreditBackfillService
-- in ascending review id order before enabling traffic. No automatic production SQL execution.
ALTER TABLE `user`
 ADD COLUMN credit_score INT NOT NULL DEFAULT 100,
 ADD CONSTRAINT ck_user_credit CHECK (credit_score BETWEEN 0 AND 120);
ALTER TABLE review
 ADD COLUMN is_hidden BOOLEAN NOT NULL DEFAULT FALSE,
 ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE review SET updated_at=created_at WHERE updated_at IS NULL;
ALTER TABLE review MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

CREATE TABLE credit_score_log (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL,
 delta INT NOT NULL, balance INT NOT NULL, requested_delta INT NOT NULL,
 reason_type VARCHAR(32) NOT NULL, source_type VARCHAR(16) NOT NULL, ref_id BIGINT NOT NULL,
 is_void BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_credit_source UNIQUE(source_type,ref_id),
 CONSTRAINT ck_credit_balance CHECK(balance BETWEEN 0 AND 120),
 CONSTRAINT ck_credit_source CHECK(source_type IN ('review','report','hide')),
 CONSTRAINT ck_credit_reason CHECK(reason_type IN ('review','auto_review','no_show','violation','hidden_recalculation')),
 CONSTRAINT fk_credit_user FOREIGN KEY(user_id) REFERENCES `user`(id),
 INDEX idx_credit_user(user_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
