package com.campusmarket.m04order.repository;

/**
 * Provisional JDBC contract for the local M04 test schema. Review column names,
 * audit fields and AUTO_INCREMENT ID generation before a formal migration.
 */
final class TradeOrderJdbcSchema {
    private TradeOrderJdbcSchema() {
    }

    static final String ID_COLUMN = "id";
    static final String COLUMNS = "id, item_id, item_title_snapshot, item_price_snapshot, item_cover_snapshot, buyer_id, seller_id, status, appoint_time, "
            + "appoint_place, agreed_at, buyer_confirmed_at, seller_confirmed_at, "
            + "completed_at, cancel_by, cancel_reason, cancelled_at, created_at, updated_at";
    static final String INSERT = "INSERT INTO trade_order (item_id, item_title_snapshot, item_price_snapshot, item_cover_snapshot, buyer_id, seller_id, status, "
            + "appoint_time, appoint_place, agreed_at, buyer_confirmed_at, "
            + "seller_confirmed_at, completed_at, cancel_by, cancel_reason, cancelled_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    static final String FIND_PENDING_FOR_UPDATE = "SELECT id FROM trade_order WHERE item_id = ? AND buyer_id = ? AND status = ? LIMIT 1 FOR UPDATE";
    static final String FIND_ITEM_ID = "SELECT item_id FROM trade_order WHERE id = ?";
    static final String FIND_PENDING_IDS_FOR_ITEM = "SELECT id FROM trade_order WHERE item_id = ? AND status = ? ORDER BY id";
    static final String HAS_RELATED_ORDER = "SELECT EXISTS(SELECT 1 FROM trade_order WHERE item_id = ? AND (buyer_id = ? OR seller_id = ?))";
    static final String FIND_PENDING_TRADE_ITEM_IDS = "SELECT DISTINCT item_id FROM trade_order WHERE seller_id = ? AND status = ? ORDER BY item_id";
    static final String FIND_BY_ID_FOR_UPDATE = "SELECT " + COLUMNS + " FROM trade_order WHERE id = ? FOR UPDATE";
    static final String ACCEPT_PENDING = "UPDATE trade_order SET status = ?, agreed_at = ? WHERE id = ? AND status = ?";
    static final String REJECT_PENDING = "UPDATE trade_order SET status = ? WHERE id = ? AND status = ?";
    static final String FIND_PENDING_FOR_ITEM_UPDATE = "SELECT " + COLUMNS + " FROM trade_order WHERE item_id = ? AND status = ? ORDER BY id FOR UPDATE";
    static final String FIND_OTHER_PENDING_FOR_ITEM_UPDATE = "SELECT " + COLUMNS + " FROM trade_order WHERE item_id = ? AND id <> ? AND status = ? ORDER BY id FOR UPDATE";
    static final String CANCEL = "UPDATE trade_order SET status = ?, cancel_by = ?, cancel_reason = ?, cancelled_at = ? WHERE id = ? AND status = ?";
    static final String CONFIRM_BUYER = "UPDATE trade_order SET buyer_confirmed_at = ? WHERE id = ? AND status = ? AND buyer_confirmed_at IS NULL";
    static final String CONFIRM_SELLER = "UPDATE trade_order SET seller_confirmed_at = ? WHERE id = ? AND status = ? AND seller_confirmed_at IS NULL";
    static final String COMPLETE_BOTH = "UPDATE trade_order SET status = ?, completed_at = ? WHERE id = ? AND status = ? AND buyer_confirmed_at IS NOT NULL AND seller_confirmed_at IS NOT NULL";
    static final String DUE_FIRST = "SELECT id, appoint_time FROM trade_order WHERE status = ? AND appoint_time <= ? ORDER BY appoint_time, id LIMIT ?";
    static final String DUE_AFTER = "SELECT id, appoint_time FROM trade_order WHERE status = ? AND appoint_time <= ? AND (appoint_time > ? OR (appoint_time = ? AND id > ?)) ORDER BY appoint_time, id LIMIT ?";
    static final String COMPLETE_DUE = "UPDATE trade_order SET status = ?, completed_at = ? WHERE id = ? AND status = ? AND appoint_time <= ?";
    static final String FIND_BY_ID = "SELECT " + COLUMNS + " FROM trade_order WHERE id = ?";
    static final String FIND_ACTIVE_FOR_USER = "SELECT " + COLUMNS + " FROM trade_order WHERE (buyer_id = ? OR seller_id = ?) AND status IN (?, ?) ORDER BY id ASC";
    static final String FIND_COMPLETED_BEFORE = "SELECT id FROM trade_order WHERE status = ? AND completed_at IS NOT NULL AND completed_at <= ? AND id > ? ORDER BY id ASC LIMIT ?";
    static final String FIND_BY_BUYER = "SELECT " + COLUMNS
            + " FROM trade_order WHERE buyer_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
    static final String COUNT_BY_BUYER = "SELECT COUNT(*) FROM trade_order WHERE buyer_id = ?";
    static final String COUNT_BY_SELLER = "SELECT COUNT(*) FROM trade_order WHERE seller_id = ?";
    static final String FIND_BY_SELLER = "SELECT " + COLUMNS
            + " FROM trade_order WHERE seller_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
}
