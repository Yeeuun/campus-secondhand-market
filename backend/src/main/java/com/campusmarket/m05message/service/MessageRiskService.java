package com.campusmarket.m05message.service;

import com.campusmarket.m05message.config.MessageRiskProperties;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Called after saving a text message while holding the conversation row lock. */
@Service
public class MessageRiskService {
    private static final Logger log = LoggerFactory.getLogger(MessageRiskService.class);
    private final MessageRiskProperties settings;
    private final ContactPolicy contacts;
    private final MessageRiskRedactor redactor;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher events;

    public MessageRiskService(MessageRiskProperties settings, ContactPolicy contacts,
                              MessageRiskRedactor redactor, JdbcTemplate jdbc, ApplicationEventPublisher events) {
        this.settings = settings;
        this.contacts = contacts;
        this.redactor = redactor;
        this.jdbc = jdbc;
        this.events = events;
    }

    /** Caller owns the writable transaction and the conversation lock. */
    public void examine(long conversationId, long senderId, long messageId, String content,
                        Instant now, List<String> knownNames) {
        if (!settings.enabled() || !contacts.assess(content).softRisk()) return;
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly())
            throw new IllegalStateException("Risk examination requires the message write transaction");
        // The existing conversation lock serializes all senders across application instances.
        var last = jdbc.query("SELECT created_at FROM m05_risk_event WHERE conversation_id=? ORDER BY created_at DESC LIMIT 1",
                (r, n) -> r.getTimestamp(1).toInstant(), conversationId);
        if (!last.isEmpty() && now.isBefore(last.get(0).plusSeconds(settings.cooldownSeconds()))) return;
        int hits = 0;
        try (var rows = jdbc.queryForStream("""
                SELECT content FROM message WHERE conversation_id=? AND sender_id=? AND msg_type='text'
                AND created_at>=? AND created_at<=? ORDER BY id DESC
                """, (r, n) -> r.getString(1), conversationId, senderId,
                Timestamp.from(now.minusSeconds(settings.windowSeconds())), Timestamp.from(now))) {
            var iterator = rows.iterator();
            while (iterator.hasNext() && hits < settings.threshold())
                if (contacts.assess(iterator.next()).softRisk()) hits++;
        }
        if (hits < settings.threshold()) return;
        String key = MessageRiskEvent.sourceKey(conversationId, messageId);
        String context = context(conversationId, knownNames);
        jdbc.update("INSERT INTO m05_risk_event(source_key,conversation_id,message_id,created_at) VALUES(?,?,?,?)",
                key, conversationId, messageId, Timestamp.from(now));
        var event = new MessageRiskEvent(conversationId, key, context);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { events.publishEvent(event); }
                catch (RuntimeException failure) {
                    log.warn("M05 risk handoff failed for source {}", key, failure);
                }
            }
        });
    }

    /** Keeps the most recent text within the limit, in chronological order. */
    public String context(long conversationId, List<String> knownNames) {
        var rows = jdbc.query("""
                SELECT content FROM message WHERE conversation_id=? AND msg_type='text' ORDER BY id DESC LIMIT ?
                """, (r, n) -> r.getString(1), conversationId, settings.contextMessages());
        var lines = new java.util.ArrayList<String>();
        int remaining = settings.contextCharacters();
        for (String row : rows) {
            String clean = redactor.redact(row, knownNames);
            int separator = lines.isEmpty() ? 0 : 1;
            if (remaining <= separator) break;
            int count = clean.codePointCount(0, clean.length());
            int take = Math.min(count, remaining - separator);
            lines.add(clean.substring(clean.offsetByCodePoints(0, count - take)));
            remaining -= take + separator;
        }
        java.util.Collections.reverse(lines);
        return String.join("\n", lines);
    }
}
