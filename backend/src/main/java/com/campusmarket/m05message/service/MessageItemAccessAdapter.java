package com.campusmarket.m05message.service;

import com.campusmarket.m02item.service.ConversationAccessPort;
import org.springframework.stereotype.Component;

/** Exposes only sold-item conversation participation to B; never grants access to every login. */
@Component
public class MessageItemAccessAdapter implements ConversationAccessPort {
    private final ConversationEligibilityService eligibility;
    public MessageItemAccessAdapter(ConversationEligibilityService eligibility) { this.eligibility = eligibility; }
    @Override public boolean hasConversationForItem(Long itemId, Long userId) {
        return itemId != null && userId != null && eligibility.isParticipant(itemId, userId);
    }
}
