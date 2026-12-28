-- Disposable CD repository tests only. Run in a NEW campus_market_cd_repro2_test.
-- Isolated repository fixture with nullable snapshot columns and test_marker.
CREATE TABLE trade_order (
 id BIGINT NOT NULL PRIMARY KEY,
 item_id BIGINT NULL, item_title_snapshot VARCHAR(40) NULL,
 item_price_snapshot DECIMAL(10,2) NULL, item_cover_snapshot VARCHAR(255) NULL,
 buyer_id BIGINT NULL, seller_id BIGINT NULL,
 status VARCHAR(20) NOT NULL, appoint_time DATETIME(6) NULL, appoint_place VARCHAR(100) NULL,
 agreed_at DATETIME(6) NULL, buyer_confirmed_at DATETIME(6) NULL,
 seller_confirmed_at DATETIME(6) NULL, completed_at DATETIME(6) NULL,
 cancel_by VARCHAR(16) NULL, cancel_reason VARCHAR(200) NULL, cancelled_at DATETIME(6) NULL,
 created_at DATETIME(6) NULL, updated_at DATETIME(6) NULL, test_marker VARCHAR(64) NOT NULL,
 KEY idx_m04_status_completed_id(status,completed_at,id),
 KEY idx_m04_buyer_status(buyer_id,status,id), KEY idx_m04_seller_status(seller_id,status,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE message (id BIGINT NOT NULL PRIMARY KEY,test_marker VARCHAR(64) NOT NULL)
 ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
