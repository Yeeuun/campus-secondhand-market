-- M04-only disposable test schema. Never apply to the team's shared database.
-- These stubs provide only IDs needed by trade_order foreign keys.
CREATE TABLE `user` (
    id BIGINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE item (
    id BIGINT NOT NULL PRIMARY KEY,
    seller_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    title VARCHAR(40) NOT NULL DEFAULT '测试商品',
    price DECIMAL(10,2) NOT NULL DEFAULT 12.50,
    cover VARCHAR(255) NOT NULL DEFAULT '/uploads/test.jpg',
    CONSTRAINT fk_m04_mock_item_seller FOREIGN KEY (seller_id) REFERENCES `user` (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
