package com.campusmarket.m05message.service;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m05message.repository.MessageRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Trusted Java boundary only. Caller validates its order and owns the surrounding transaction. */
@Service
public class OrderNotificationService {
    public record OrderNotice(long itemId,long buyerId,long sellerId,long recipientId,String eventKey,String content) {}
    private final ItemMessagingQuery items;
    private final UserDirectoryService users;
    private final MessageRepository messages;
    private final Clock clock;
    public OrderNotificationService(ItemMessagingQuery items,UserDirectoryService users,MessageRepository messages,Clock clock) {
        this.items=items; this.users=users; this.messages=messages; this.clock=clock;
    }
    /** Must use the same transaction manager/data source as the order. eventKey is globally unique per recipient event. */
    @Transactional(propagation=Propagation.MANDATORY)
    public long notifyOrderEvent(OrderNotice event) {
        if(event==null || event.itemId()<=0 || event.buyerId()<=0 || event.sellerId()<=0 || event.buyerId()==event.sellerId()
            || (event.recipientId()!=event.buyerId() && event.recipientId()!=event.sellerId())
            || event.eventKey()==null || !event.eventKey().matches("[A-Za-z0-9._:-]{1,160}")
            || event.content()==null || event.content().isBlank() || event.content().codePointCount(0,event.content().length())>500)
            throw new IllegalArgumentException("Invalid order notification");
        var item=items.lock(event.itemId());
        if(item==null || item.sellerId()!=event.sellerId()) throw new IllegalArgumentException("Item and seller mismatch");
        var first=users.lock(Math.min(event.buyerId(),event.sellerId()));
        var second=users.lock(Math.max(event.buyerId(),event.sellerId()));
        if(first==null || second==null) throw new IllegalArgumentException("Participant not found");
        var conversation=messages.lockByItem(event.itemId(),event.buyerId());
        if(conversation!=null && conversation.sellerId()!=event.sellerId()) throw new IllegalArgumentException("Conversation seller mismatch");
        var previous=messages.notice(event.eventKey());
        if(previous!=null) {
            if(conversation==null || previous.conversationId()!=conversation.id() || previous.recipientId()!=event.recipientId() || !previous.content().equals(event.content()))
                throw new IllegalArgumentException("Event key was reused for another notification");
            return conversation.id();
        }
        long id=conversation==null?messages.create(item.id(),event.buyerId(),event.sellerId(),item.title(),clock.instant()):conversation.id();
        messages.notice(id,event.recipientId(),event.eventKey(),event.content(),clock.instant());
        return id;
    }
}
