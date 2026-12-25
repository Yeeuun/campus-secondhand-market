-- Shared by all application instances. A paused backfill survives process restarts.
CREATE TABLE IF NOT EXISTS credit_maintenance (
 id INT NOT NULL PRIMARY KEY,
 paused BOOLEAN NOT NULL DEFAULT FALSE,
 last_review_id BIGINT NOT NULL DEFAULT 0,
 CONSTRAINT ck_credit_maintenance_id CHECK (id = 1),
 CONSTRAINT ck_credit_maintenance_cursor CHECK (last_review_id >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO credit_maintenance(id,paused,last_review_id) VALUES(1,FALSE,0)
 ON DUPLICATE KEY UPDATE id=VALUES(id);
-- Page serialization is separate: paused online requests can still read the gate and fail promptly.
CREATE TABLE IF NOT EXISTS credit_backfill_lock (
 id INT NOT NULL PRIMARY KEY,
 CONSTRAINT ck_credit_backfill_lock_id CHECK (id = 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO credit_backfill_lock(id) VALUES(1) ON DUPLICATE KEY UPDATE id=VALUES(id);
