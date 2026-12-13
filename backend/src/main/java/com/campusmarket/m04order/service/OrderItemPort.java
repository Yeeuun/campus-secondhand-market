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

    /**
     * B/A policy hook for an administrator cancelling a pending trade. The caller already holds
     * the item lock. The adapter must check current item/moderation state and authoritative seller
     * account status in this transaction. Return RESTORED only after setting on_sale; otherwise
     * leave the item safely unavailable and return KEPT_UNAVAILABLE. The default fails closed
     * until the team integration contract is implemented.
     */
    default AdminCancellationItemDisposition handleAdminCancellation(LockedItem item) {
        throw new UnsupportedOperationException("Admin cancellation item policy is not integrated");
    }

    enum AdminCancellationItemDisposition { RESTORED_ON_SALE, KEPT_UNAVAILABLE }

    record LockedItem(long itemId, long sellerId, String status, String title, BigDecimal price, String cover) {}
}
