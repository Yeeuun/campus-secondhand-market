-- M04-only transactional notice recorder. Never apply to a shared or production database.
CREATE TABLE m04_test_order_notice (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_m04_test_notice_order (order_id, event_type, recipient_id),
    CONSTRAINT fk_m04_test_notice_order FOREIGN KEY (order_id)
        REFERENCES trade_order (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
