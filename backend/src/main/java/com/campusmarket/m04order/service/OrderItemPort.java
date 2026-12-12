package com.campusmarket.m04order.service;

/** Pending B-module contract. Must use the same DataSource and transaction as M04. */
public interface OrderItemPort {
    /** Locks the item row before checking current sale state; null means not found. */
    LockedItem lockById(long itemId);

    record LockedItem(long itemId, long sellerId, String status) {}
}
