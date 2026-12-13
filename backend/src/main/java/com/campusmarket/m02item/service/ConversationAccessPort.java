package com.campusmarket.m02item.service;

/** A/M05 decides whether a viewer participated in a conversation for a sold item. */
public interface ConversationAccessPort {
    boolean hasConversationForItem(Long itemId, Long userId);
}
