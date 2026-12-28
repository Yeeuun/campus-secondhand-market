CREATE TABLE wanted_post (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    buyer_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    title VARCHAR(40) NOT NULL,
    max_price DECIMAL(12,2) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'open',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_wanted_post_status CHECK (status IN ('open', 'closed', 'off_shelf'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
