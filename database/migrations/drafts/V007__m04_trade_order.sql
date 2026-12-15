-- M04 draft only: V007 and the physical FK / ID policies are not team-frozen.
-- New-table proposal; inspect existing schema and history before promotion. Do not run as an upgrade.
-- Requires the agreed user and item schemas first. No mock dependencies or seed data.
-- DATETIME values are Asia/Shanghai wall time; session/server timezone for defaults must be aligned.
CREATE TABLE trade_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    item_id BIGINT NOT NULL,
    item_title_snapshot VARCHAR(40) NOT NULL,
    item_price_snapshot DECIMAL(10,2) NOT NULL,
    item_cover_snapshot VARCHAR(255) NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    appoint_time DATETIME(6) NOT NULL,
    appoint_place VARCHAR(100) NOT NULL,
    agreed_at DATETIME(6) NULL,
    buyer_confirmed_at DATETIME(6) NULL,
    seller_confirmed_at DATETIME(6) NULL,
    completed_at DATETIME(6) NULL,
    cancel_by VARCHAR(16) NULL,
    cancel_reason VARCHAR(200) NULL,
    cancelled_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_m04_buyer_created_id (buyer_id, created_at, id),
    KEY idx_m04_seller_created_id (seller_id, created_at, id),
    KEY idx_m04_item_status_id (item_id, status, id),
    KEY idx_m04_item_buyer_status (item_id, buyer_id, status),
    KEY idx_m04_status_appoint_id (status, appoint_time, id),
    KEY idx_m04_status_completed_id (status, completed_at, id),
    KEY idx_m04_seller_status_item (seller_id, status, item_id),
    CONSTRAINT fk_m04_order_item FOREIGN KEY (item_id) REFERENCES item (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_m04_order_buyer FOREIGN KEY (buyer_id) REFERENCES `user` (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_m04_order_seller FOREIGN KEY (seller_id) REFERENCES `user` (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_m04_order_status CHECK (status IN
        ('pending_confirm', 'pending_trade', 'completed', 'rejected', 'cancelled')),
    CONSTRAINT chk_m04_order_cancel_by CHECK (cancel_by IS NULL OR cancel_by IN
        ('buyer', 'seller', 'admin', 'system'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
