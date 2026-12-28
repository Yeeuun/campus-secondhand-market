package com.campusmarket.m05message.service;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m05message.entity.Conversation;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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

    private record Scope(long itemId, long buyerId) implements Comparable<Scope> {
        @Override public int compareTo(Scope other) {
            int item = Long.compare(itemId, other.itemId);
            return item != 0 ? item : Long.compare(buyerId, other.buyerId);
        }
    }

    /** Batch path never acquires item/user locks or creates conversations. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> notifyOrderEvents(List<OrderNotice> events) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly())
            throw new IllegalStateException("Batch notices require the caller's writable transaction");
        if (events == null || events.isEmpty()) throw new IllegalArgumentException("Order notices are required");

        TreeMap<String,OrderNotice> unique = new TreeMap<>();
        TreeMap<Scope,Long> sellers = new TreeMap<>();
        TreeSet<Long> userIds = new TreeSet<>();
        TreeSet<Long> itemIds = new TreeSet<>();
        for (OrderNotice event : events) {
            if (event == null || event.itemId() <= 0 || event.buyerId() <= 0 || event.sellerId() <= 0
                    || event.buyerId() == event.sellerId()
                    || (event.recipientId() != event.buyerId() && event.recipientId() != event.sellerId())
                    || event.eventKey() == null || !event.eventKey().matches("[A-Za-z0-9._:-]{1,160}")
                    || event.content() == null || event.content().isBlank()
                    || event.content().codePointCount(0,event.content().length()) > 500)
                throw new IllegalArgumentException("Invalid order notification");
            OrderNotice previous = unique.putIfAbsent(event.eventKey(), event);
            if (previous != null && !previous.equals(event))
                throw new IllegalArgumentException("Event key was reused for another notification");
            Scope scope = new Scope(event.itemId(), event.buyerId());
            Long seller = sellers.putIfAbsent(scope, event.sellerId());
            if (seller != null && seller != event.sellerId())
                throw new IllegalArgumentException("Conversation seller mismatch");
            itemIds.add(event.itemId());
            userIds.add(event.buyerId()); userIds.add(event.sellerId());
        }

        for (long itemId : itemIds) {
            var item = items.find(itemId); // Caller already holds the item row lock.
            if (item == null) throw new IllegalArgumentException("Item not found");
            for (var entry : sellers.entrySet())
                if (entry.getKey().itemId() == itemId && entry.getValue() != item.sellerId())
                    throw new IllegalArgumentException("Item and seller mismatch");
        }
        for (long userId : userIds) // Existing banned accounts may receive internal notices.
            if (users.find(userId) == null) throw new IllegalArgumentException("Participant not found");

        TreeMap<Scope,Conversation> scopes = new TreeMap<>();
        for (var entry : sellers.entrySet()) {
            Conversation conversation = messages.byItem(entry.getKey().itemId(), entry.getKey().buyerId());
            if (conversation == null) throw new M05Exception(409,"CONVERSATION_REQUIRED","订单通知需要已有合法会话");
            if (conversation.sellerId() != entry.getValue()) throw new IllegalArgumentException("Conversation seller mismatch");
            scopes.put(entry.getKey(), conversation);
        }
        TreeMap<Long,Conversation> locked = new TreeMap<>();
        for (Conversation conversation : scopes.values()) locked.put(conversation.id(), conversation);
        for (var entry : locked.entrySet()) {
            Conversation current = messages.lock(entry.getKey());
            Conversation expected = entry.getValue();
            if (current == null || current.itemId() != expected.itemId() || current.buyerId() != expected.buyerId()
                    || current.sellerId() != expected.sellerId()) throw new IllegalArgumentException("Conversation changed");
        }

        TreeSet<String> alreadySent = new TreeSet<>();
        for (var entry : unique.entrySet()) {
            OrderNotice event = entry.getValue();
            Conversation conversation = scopes.get(new Scope(event.itemId(),event.buyerId()));
            var previous = messages.notice(entry.getKey());
            if (previous != null) {
                if (previous.conversationId() != conversation.id() || previous.recipientId() != event.recipientId()
                        || !previous.content().equals(event.content()))
                    throw new IllegalArgumentException("Event key was reused for another notification");
                alreadySent.add(entry.getKey());
            }
        }
        var now = clock.instant();
        for (Conversation conversation : locked.values()) {
            for (var entry : unique.entrySet()) {
                OrderNotice event = entry.getValue();
                if (scopes.get(new Scope(event.itemId(),event.buyerId())).id() == conversation.id()
                        && !alreadySent.contains(entry.getKey()))
                    messages.notice(conversation.id(),event.recipientId(),entry.getKey(),event.content(),now);
            }
        }
        return events.stream().map(event -> scopes.get(new Scope(event.itemId(),event.buyerId())).id()).toList();
    }
}
