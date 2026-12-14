-- MySQL 8.0+. Apply ONCE after A/B/C shared tables exist. No A/B/C tables are created here.
-- ABC baseline V001-V007 precedes this D draft. Cross-module foreign keys await A review; no root V002 is required.
CREATE TABLE review (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT NOT NULL, item_id BIGINT NOT NULL,
 from_user_id BIGINT NOT NULL, to_user_id BIGINT NOT NULL,
 level VARCHAR(10) NOT NULL, content VARCHAR(200) NOT NULL DEFAULT '',
 images JSON NOT NULL, is_auto_good BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_review_author UNIQUE(order_id,from_user_id),
 CONSTRAINT ck_review_level CHECK(level IN ('good','medium','bad')),
 INDEX idx_review_item(item_id,created_at,id),
 INDEX idx_review_recipient(to_user_id,created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE report (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 order_id BIGINT NULL, reason VARCHAR(32) NOT NULL, description VARCHAR(200) NOT NULL DEFAULT '',
 status VARCHAR(16) NOT NULL DEFAULT 'pending', resolution VARCHAR(500),
 created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
 CONSTRAINT ck_report_type CHECK(target_type IN ('item','user','order')),
 CONSTRAINT ck_report_status CHECK(status IN ('pending','processed','rejected')),
 INDEX idx_report_duplicate(reporter_id,target_type,target_id,created_at),
 INDEX idx_report_queue(status,created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Technical mutex table; one row per reporter+object, not a new product entity.
-- Never delete guard rows while submissions can run. A normal DELETE would break exclusion.
CREATE TABLE report_guard (
 reporter_id BIGINT NOT NULL, target_type VARCHAR(16) NOT NULL, target_id BIGINT NOT NULL,
 PRIMARY KEY(reporter_id,target_type,target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
