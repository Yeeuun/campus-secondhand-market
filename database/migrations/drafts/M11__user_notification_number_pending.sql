-- V2.6 M11 draft. Coordinate the formal migration number before promotion.
-- Apply after the user table exists. Do not run against a production database as a draft.
CREATE TABLE user_notification (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(120) NOT NULL,
    content VARCHAR(500) NOT NULL,
    ref_type VARCHAR(32) NOT NULL,
    ref_id BIGINT NOT NULL,
    is_read TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_m11_user_notification PRIMARY KEY (id),
    CONSTRAINT fk_m11_notification_user FOREIGN KEY (user_id) REFERENCES `user` (id),
    CONSTRAINT uq_m11_notification_ref UNIQUE (user_id, type, ref_id),
    KEY idx_m11_notification_page (user_id, id),
    KEY idx_m11_notification_unread (user_id, is_read, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
