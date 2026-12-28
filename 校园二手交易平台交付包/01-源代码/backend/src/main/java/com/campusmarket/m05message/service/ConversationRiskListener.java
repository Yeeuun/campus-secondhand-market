package com.campusmarket.m05message.service;

import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m10audit.AiAuditIntake.ConversationRiskDetected;
import java.time.Clock;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** M10 publishes outside the source transaction. Conversation lock serializes duplicate deliveries. */
@Service
public class ConversationRiskListener {
    private final MessageRepository messages;
    private final Clock clock;

    public ConversationRiskListener(MessageRepository messages, Clock clock) {
        this.messages = messages;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onRisk(ConversationRiskDetected event) {
        if (event.conversationId() <= 0 || event.sourceKey() == null
                || !event.sourceKey().matches("m05:[1-9][0-9]*:[1-9][0-9]*")) return;
        var conversation = messages.lock(event.conversationId());
        if (conversation == null || !event.sourceKey().startsWith("m05:" + conversation.id() + ":")) return;
        for (long recipient : new long[]{conversation.buyerId(), conversation.sellerId()}) {
            String key = "m05-risk:" + event.sourceKey() + ":" + recipient;
            if (messages.notice(key) == null)
                messages.notice(conversation.id(), recipient, key,
                        "本次对话存在潜在交易风险，请谨慎核实，避免站外联系或提前付款。", clock.instant());
        }
    }
}
