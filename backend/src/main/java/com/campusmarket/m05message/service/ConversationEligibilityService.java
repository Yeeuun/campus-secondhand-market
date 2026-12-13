package com.campusmarket.m05message.service;

import com.campusmarket.m05message.repository.MessageRepository;
import org.springframework.stereotype.Service;

/**
 * Internal authorization query for existing M05 conversations. This service has no HTTP route and
 * does not infer identity from a request. Callers must supply IDs obtained from their trusted
 * CurrentUserService and authoritative item/order data.
 */
@Service
public class ConversationEligibilityService {
    private final ItemMessagingQuery items;
    private final MessageRepository messages;

    public ConversationEligibilityService(ItemMessagingQuery items, MessageRepository messages) {
        this.items = items;
        this.messages = messages;
    }

    /** Exact buyer/seller/item tuple check for C's order preconditions. */
    public boolean hasPriorConversation(long itemId, long buyerId, long sellerId) {
        if (itemId <= 0 || buyerId <= 0 || sellerId <= 0 || buyerId == sellerId) return false;
        ItemMessagingQuery.Item item = items.find(itemId);
        return item != null && item.sellerId() == sellerId
                && messages.hasConversation(itemId, buyerId, sellerId);
    }

    /** Participant check for B's item detail authorization, bound to the current item's real seller. */
    public boolean isParticipant(long itemId, long userId) {
        if (itemId <= 0 || userId <= 0) return false;
        ItemMessagingQuery.Item item = items.find(itemId);
        return item != null && messages.hasParticipantConversation(itemId, userId, item.sellerId());
    }
}
