-- M01 LOCAL DRAFT: V001 is NOT a team-frozen number. Coordinate before promotion.
-- MySQL 8.x / campus_market. Inspect existing tables BEFORE applying; no DROP, seed or overwrite.
-- Rollback: export data first; manually remove only these two M01 tables if no dependants exist.
CREATE TABLE `user` (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    nickname VARCHAR(64) NOT NULL,
    avatar_url VARCHAR(512) NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'user',
    status VARCHAR(16) NOT NULL DEFAULT 'active',
    registered_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_m01_user_email UNIQUE (email),
    CONSTRAINT ck_m01_user_role CHECK (role IN ('user','admin')),
    CONSTRAINT ck_m01_user_status CHECK (status IN ('active','banned'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE email_verification_code (
    email VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    code_digest CHAR(64) CHARACTER SET ascii NULL,
    expires_at DATETIME(6) NULL,
    sent_at DATETIME(6) NULL,
    failures INT NOT NULL DEFAULT 0,
    consumed BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (email),
    CONSTRAINT ck_m01_code_failures CHECK (failures BETWEEN 0 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
