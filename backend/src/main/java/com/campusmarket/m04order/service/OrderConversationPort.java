package com.campusmarket.m04order.service;

/** Read-only lookup of an existing valid conversation for this item and its two parties. */
public interface OrderConversationPort {
    boolean hasConversation(long itemId, long buyerId, long sellerId);
}
