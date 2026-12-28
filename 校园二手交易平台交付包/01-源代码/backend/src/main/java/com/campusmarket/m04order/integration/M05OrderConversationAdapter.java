package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.service.OrderConversationPort;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Delegates the read-only eligibility check within the caller's transaction. */
@Component
@ConditionalOnProperty(name = "m04.order.enabled", havingValue = "true")
public class M05OrderConversationAdapter implements OrderConversationPort {
    private final ConversationEligibilityService service;

    public M05OrderConversationAdapter(ConversationEligibilityService service) {
        this.service = service;
    }

    @Override
    public boolean hasConversation(long itemId, long buyerId, long sellerId) {
        return service.hasPriorConversation(itemId, buyerId, sellerId);
    }
}
