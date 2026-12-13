package com.campusmarket.m04order.service;

import java.math.BigDecimal;

/** Pending B-module contract. Must use the same DataSource and transaction as M04. */
public interface OrderItemPort {
    /** Locks the item row before checking current sale state; null means not found. */
    LockedItem lockById(long itemId);

    /** Called after lockById in the same transaction; B owns the item update. */
    void markSold(long itemId);

    /** Restore only a sold item; B must use the caller transaction and reject a failed update. */
    void restoreOnSaleIfSold(long itemId);

    record LockedItem(long itemId, long sellerId, String status, String title, BigDecimal price, String cover) {}
}
