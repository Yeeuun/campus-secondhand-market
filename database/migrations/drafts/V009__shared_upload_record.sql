-- A-owned metadata for item/review uploads. Existing files have no inferred owner.
CREATE TABLE upload_record (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL,
 `usage` VARCHAR(16) NOT NULL,
 url VARCHAR(255) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 UNIQUE KEY uq_upload_url(url),
 KEY idx_upload_owner_usage(owner_id,`usage`),
 CONSTRAINT ck_upload_usage CHECK (`usage` IN ('item','review'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
