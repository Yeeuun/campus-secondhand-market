package com.campusmarket.m04order.repository;

/**
 * Provisional JDBC contract for the local M04 test schema. Review column names,
 * audit fields and AUTO_INCREMENT ID generation before a formal migration.
 */
final class TradeOrderJdbcSchema {
    private TradeOrderJdbcSchema() {
    }

    static final String ID_COLUMN = "id";
    static final String COLUMNS = "id, item_id, buyer_id, seller_id, status, appoint_time, "
            + "appoint_place, agreed_at, buyer_confirmed_at, seller_confirmed_at, "
            + "completed_at, cancel_by, created_at, updated_at";
    static final String INSERT = "INSERT INTO trade_order (item_id, buyer_id, seller_id, status, "
            + "appoint_time, appoint_place, agreed_at, buyer_confirmed_at, "
            + "seller_confirmed_at, completed_at, cancel_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    static final String FIND_BY_ID = "SELECT " + COLUMNS + " FROM trade_order WHERE id = ?";
    static final String FIND_BY_BUYER = "SELECT " + COLUMNS
            + " FROM trade_order WHERE buyer_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
    static final String COUNT_BY_BUYER = "SELECT COUNT(*) FROM trade_order WHERE buyer_id = ?";
    static final String COUNT_BY_SELLER = "SELECT COUNT(*) FROM trade_order WHERE seller_id = ?";
    static final String FIND_BY_SELLER = "SELECT " + COLUMNS
            + " FROM trade_order WHERE seller_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
}
