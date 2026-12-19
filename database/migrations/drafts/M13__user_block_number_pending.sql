-- M13 independent draft. Assign a team-approved migration number before promotion; do not run automatically.
-- MySQL 8 / InnoDB. Additive only; preserves existing Sprint 1 rows.
CREATE TABLE user_block (
    blocker_id BIGINT NOT NULL,
    blocked_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_m13_user_block PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT ck_m13_not_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT fk_m13_blocker FOREIGN KEY (blocker_id) REFERENCES `user` (id),
    CONSTRAINT fk_m13_blocked FOREIGN KEY (blocked_id) REFERENCES `user` (id),
    INDEX idx_m13_blocked_blocker (blocked_id, blocker_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
