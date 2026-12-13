package com.campusmarket.m05message.service;

import com.campusmarket.m02item.service.ConversationAccessPort;
import com.campusmarket.m05message.repository.MessageRepository;
import org.springframework.stereotype.Component;

/** Exposes only sold-item conversation participation to B; never grants access to every login. */
@Component
public class MessageItemAccessAdapter implements ConversationAccessPort {
    private final MessageRepository messages;
    public MessageItemAccessAdapter(MessageRepository messages) { this.messages = messages; }
    @Override public boolean hasConversationForItem(Long itemId, Long userId) {
        return itemId != null && userId != null && messages.hasConversationForItem(itemId, userId);
    }
}
