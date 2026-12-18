package com.campusmarket.m05message.service;

import com.campusmarket.m05message.config.MessageRiskProperties;
import com.campusmarket.m10audit.AiAuditIntake;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Called after saving a text message while holding the conversation row lock. */
@Service
public class MessageRiskService {
    private final MessageRiskProperties settings;
    private final ContactPolicy contacts;
    private final MessageRiskRedactor redactor;
    private final JdbcTemplate jdbc;
    private final AiAuditIntake intake;

    public MessageRiskService(MessageRiskProperties settings, ContactPolicy contacts,
                              MessageRiskRedactor redactor, JdbcTemplate jdbc, AiAuditIntake intake) {
        this.settings = settings;
        this.contacts = contacts;
        this.redactor = redactor;
        this.jdbc = jdbc;
        this.intake = intake;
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
        // M10 registers its own after-commit dispatch in this transaction.
        intake.submit(AiAuditIntake.Target.conversation, conversationId, key, context, List.of());
    }

    /** Keeps recent ordinary messages in order within the character limit. */
    public String context(long conversationId, List<String> knownNames) {
        var rows = jdbc.query("""
                SELECT content FROM message WHERE conversation_id=? AND msg_type='text' ORDER BY id DESC LIMIT ?
                """, (r, n) -> r.getString(1), conversationId, settings.contextMessages());
        var lines = new java.util.ArrayList<String>();
        int remaining = settings.contextCharacters();
        for (int i = 0; i < rows.size(); i++) {
            String row = rows.get(i);
            String clean = redactor.redact(row, knownNames);
            int separator = lines.isEmpty() ? 0 : 1;
            if (remaining <= separator) break;
            int count = clean.codePointCount(0, clean.length());
            // Reserve space for the remaining messages and their separators.
            int slots = rows.size() - i;
            int available = remaining - separator;
            int share = Math.max(1, (available - (slots - 1)) / slots);
            int take = Math.min(count, Math.min(available, share));
            lines.add(clean.substring(clean.offsetByCodePoints(0, count - take)));
            remaining -= take + separator;
        }
        java.util.Collections.reverse(lines);
        return String.join("\n", lines);
    }
}
