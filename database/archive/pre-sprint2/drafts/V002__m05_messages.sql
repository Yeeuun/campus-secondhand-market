-- M05 local draft; V002 is NOT reserved. Coordinate numbering before team application.
-- Apply only after M01 user migration. Never drop/recreate existing tables.
CREATE TABLE conversation (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 item_id BIGINT NOT NULL,
 buyer_id BIGINT NOT NULL,
 seller_id BIGINT NOT NULL,
 item_title VARCHAR(255) NOT NULL,
 buyer_read_id BIGINT NOT NULL DEFAULT 0,
 seller_read_id BIGINT NOT NULL DEFAULT 0,
 created_at DATETIME(6) NOT NULL,
 last_message_at DATETIME(6) NOT NULL,
 CONSTRAINT uq_conversation_item_buyer UNIQUE(item_id,buyer_id),
 CONSTRAINT ck_conversation_participants CHECK(buyer_id <> seller_id),
 CONSTRAINT ck_conversation_cursors CHECK(buyer_read_id >= 0 AND seller_read_id >= 0),
 INDEX idx_conversation_buyer(buyer_id,id),
 INDEX idx_conversation_seller(seller_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE message (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 conversation_id BIGINT NOT NULL,
 sender_id BIGINT NOT NULL,
 content VARCHAR(500) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT fk_message_conversation FOREIGN KEY(conversation_id) REFERENCES conversation(id),
 CONSTRAINT ck_message_content CHECK(CHAR_LENGTH(content) BETWEEN 1 AND 500),
 INDEX idx_message_conversation(conversation_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
