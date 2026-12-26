-- Local JdbcTemplate test schema only. Not a formal database/migrations script.
-- Provisional: AUTO_INCREMENT ID, confirmation column names, audit columns,
-- FK actions, DATETIME precision and CHECK constraints require team review.
CREATE TABLE trade_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    item_id BIGINT NOT NULL,
    item_title_snapshot VARCHAR(40) NOT NULL,
    item_price_snapshot DECIMAL(10,2) NOT NULL,
    item_cover_snapshot VARCHAR(255) NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    appoint_time DATETIME NOT NULL,
    appoint_place VARCHAR(100) NOT NULL,
    agreed_at DATETIME NULL,
    buyer_confirmed_at DATETIME NULL,
    seller_confirmed_at DATETIME NULL,
    completed_at DATETIME NULL,
    cancel_by VARCHAR(16) NULL,
    cancel_reason VARCHAR(200) NULL,
    cancelled_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_m04_order_item_buyer_status (item_id, buyer_id, status),
    KEY idx_m04_order_item_status (item_id, status),
    KEY idx_m04_order_status_appoint_id (status, appoint_time, id),
    KEY idx_m04_order_status_completed_id (status, completed_at, id),
    KEY idx_m04_order_buyer_created_id (buyer_id, created_at, id),
    KEY idx_m04_order_seller_created_id (seller_id, created_at, id),
    CONSTRAINT fk_m04_order_item FOREIGN KEY (item_id) REFERENCES item (id),
    CONSTRAINT fk_m04_order_buyer FOREIGN KEY (buyer_id) REFERENCES `user` (id),
    CONSTRAINT fk_m04_order_seller FOREIGN KEY (seller_id) REFERENCES `user` (id),
    CONSTRAINT chk_m04_order_status CHECK (status IN
        ('pending_confirm', 'pending_trade', 'completed', 'rejected', 'cancelled')),
    CONSTRAINT chk_m04_order_cancel_by CHECK (cancel_by IS NULL OR cancel_by IN
        ('buyer', 'seller', 'admin', 'system'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
