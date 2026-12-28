package com.campusmarket.m05message;

import com.campusmarket.m05message.service.MessageRiskEvent;
import com.campusmarket.m05message.service.MessageRiskService;
import com.campusmarket.m13block.service.BlockService;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:m05risk;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql",
        "m05.dev-items-enabled=false", "m05.risk.enabled=true",
        "m05.risk.threshold=3", "m05.risk.window-seconds=60",
        "m05.risk.context-messages=2", "m05.risk.context-characters=20",
        "m05.risk.cooldown-seconds=300"})
@ActiveProfiles("test") @AutoConfigureMockMvc
@Import({MessageAcceptance.Support.class, MessageRiskIntegrationTest.IntakeSupport.class}) @RecordApplicationEvents
class MessageRiskIntegrationTest extends MessageAcceptance {
    @org.springframework.boot.test.context.TestConfiguration
    static class IntakeSupport {
        @org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary
        com.campusmarket.m10audit.AiAuditIntake testIntake(org.springframework.context.ApplicationEventPublisher publisher) {
            return (target, id, key, context, images) -> {
                if (target != com.campusmarket.m10audit.AiAuditIntake.Target.conversation || key.length() > 80)
                    throw new IllegalArgumentException();
                org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { publisher.publishEvent(new MessageRiskEvent(id, key, context)); }
                    });
            };
        }
    }
    @Autowired ApplicationEvents events;
    @Autowired MessageRiskService risk;
    @Autowired BlockService blocks;
    @Autowired org.springframework.context.ApplicationEventPublisher publisher;

    long count(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m05_risk_event WHERE conversation_id=?", Long.class, id);
    }
    long published() { return events.stream(MessageRiskEvent.class).count(); }

    @Test void sexualSuggestionsUseExistingThresholdAndHardBlocksAreNotSubmitted() {
        long id = conversation();
        messages.send(id, "酒店可以开房吗");
        messages.send(id, "性教育教材，约个时间交易");
        messages.send(id, "开房吗");
        messages.send(id, "搞 黄 吗");
        assertThat(count(id)).isZero();
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=?", Long.class, id);
        code(() -> messages.send(id, "约炮吗"), "CONTACT_BLOCKED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=?", Long.class, id))
                .isEqualTo(before);
        assertThat(published()).isZero();
        messages.send(id, "求性感照");
        assertThat(count(id)).isEqualTo(1);
        assertThat(published()).isEqualTo(1);
    }

    @Test void tcP210RiskAndCooldown() {
        long id = conversation();
        messages.send(id, "正常价格 100 元");
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        assertThat(count(id)).isZero();
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        assertThat(count(id)).isEqualTo(1);
        assertThat(published()).isEqualTo(1);
        assertThat(risk.context(id, java.util.List.of()).codePointCount(0, risk.context(id, java.util.List.of()).length()))
                .isLessThanOrEqualTo(20);
    }
    @Test void rollbackAndRejectedMessagesNeverPublish() {
        long id = conversation();
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        transaction.executeWithoutResult(status -> {
            messages.send(id, "私聊");
            status.setRollbackOnly();
        });
        assertThat(count(id)).isZero();
        assertThat(published()).isZero();
        code(() -> messages.send(id, "微信 13800138000"), "CONTACT_BLOCKED");
        blocks.block(seller.id());
        as(seller); blocks.block(buyer.id());
        code(() -> messages.send(id, "私聊"), "USER_BLOCKED");
        as(buyer); blocks.unblock(seller.id());
        code(() -> messages.send(id, "私聊"), "USER_BLOCKED");
        assertThat(count(id)).isZero();
        assertThat(published()).isZero();
    }
    @Test void windowIncludesBoundaryAndExcludesOlderAndSystemNotices() {
        long id = conversation();
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        jdbc.update("INSERT INTO message(conversation_id,recipient_id,event_key,msg_type,content,created_at) VALUES(?,?,?,'system_notice',?,?)",
                id, buyer.id(), "risk-test:" + id, "私聊", Timestamp.from(now));
        jdbc.update("INSERT INTO message(conversation_id,sender_id,content,created_at) VALUES(?,?,?,?)",
                id, buyer.id(), "私聊", Timestamp.from(now.minusSeconds(61)));
        jdbc.update("INSERT INTO message(conversation_id,sender_id,content,created_at) VALUES(?,?,?,?)",
                id, buyer.id(), "私聊", Timestamp.from(now.minusSeconds(60)));
        jdbc.update("INSERT INTO message(conversation_id,sender_id,content,created_at) VALUES(?,?,?,?)",
                id, buyer.id(), "私聊", Timestamp.from(now.minusSeconds(30)));
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO message(conversation_id,sender_id,content,created_at) VALUES(?,?,?,?)",
                    id, buyer.id(), "私聊", Timestamp.from(now));
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM message WHERE conversation_id=? AND sender_id=? AND msg_type='text'
                    AND created_at>=? AND created_at<=?
                    """, Integer.class, id, buyer.id(), Timestamp.from(now.minusSeconds(60)), Timestamp.from(now)))
                    .isEqualTo(3);
            long message = jdbc.queryForObject("SELECT MAX(id) FROM message WHERE conversation_id=?", Long.class, id);
            risk.examine(id, buyer.id(), message, "私聊", now, java.util.List.of());
        });
        assertThat(count(id)).isEqualTo(1);
    }
    @Test void concurrentSendsCreateOneEvent() throws Exception {
        long id = conversation();
        parallel(8, () -> { as(buyer); return messages.send(id, "私聊").id(); });
        assertThat(count(id)).isEqualTo(1);
        assertThat(published()).isEqualTo(1);
    }
    @Test void singleSoftAndFrequentNormalMessagesDoNotSubmitDuringCooldown() {
        long id = conversation();
        for (int i = 0; i < 10; i++) messages.send(id, "正常沟通");
        messages.send(id, "私聊");
        assertThat(count(id)).isZero();
        assertThat(published()).isZero();
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        assertThat(count(id)).isEqualTo(1);
        messages.send(id, "私聊");
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=?", Long.class, id);
        code(() -> messages.send(id, "微信 13800138000"), "CONTACT_BLOCKED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=?", Long.class, id))
                .isEqualTo(before);
        assertThat(count(id)).isEqualTo(1);
        assertThat(published()).isEqualTo(1);
    }

    @Test void riskNoticesAreExcludedFromUnreadAndContext() {
        long id = conversation();
        var message = messages.send(id, "正常沟通");
        messages.read(id, message.id());
        as(seller);
        messages.read(id, message.id());
        var event = new com.campusmarket.m10audit.AiAuditIntake.ConversationRiskDetected(
                id, MessageRiskEvent.sourceKey(id, message.id()));
        publisher.publishEvent(event);
        assertThat(messages.list(null, 30).totalUnread()).isZero();
        assertThat(messages.history(id, null, null, 30).conversation().unreadCount()).isZero();
        as(buyer);
        assertThat(messages.list(null, 30).totalUnread()).isZero();
        assertThat(risk.context(id, java.util.List.of())).isEqualTo("正常沟通");
        jdbc.update("INSERT INTO message(conversation_id,recipient_id,event_key,msg_type,content,created_at) VALUES(?,?,?,'system_notice',?,?)",
                id, seller.id(), "order:test:" + id, "订单通知", Timestamp.from(Instant.now()));
        as(seller);
        assertThat(messages.list(null, 30).totalUnread()).isEqualTo(1);
        assertThat(risk.context(id, java.util.List.of())).isEqualTo("正常沟通");
    }
    @Test void softHitsAreCountedPerSenderAndCooldownIsPerConversation() {
        long id = conversation();
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        as(seller);
        messages.send(id, "私聊");
        assertThat(count(id)).isZero();
        as(buyer);
        messages.send(id, "私聊");
        assertThat(count(id)).isEqualTo(1);
        as(seller);
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        assertThat(count(id)).isEqualTo(1);
        assertThat(published()).isEqualTo(1);
    }
    @Test void contextRetainsFiveRecentOrdinaryMessagesWithinTheLengthLimit() {
        long id = conversation();
        for (int i = 0; i < 6; i++) messages.send(id, "甲".repeat(300) + "标记" + i);
        var service = new MessageRiskService(
                new com.campusmarket.m05message.config.MessageRiskProperties(true, 3, 60, 5, 1200, 300),
                null, new com.campusmarket.m05message.service.MessageRiskRedactor(), jdbc, null);
        String context = service.context(id, java.util.List.of());
        String[] lines = context.split("\n");
        assertThat(lines).hasSize(5);
        assertThat(context.codePointCount(0, context.length())).isLessThanOrEqualTo(1200);
        for (int i = 0; i < lines.length; i++) assertThat(lines[i]).endsWith("标记" + (i + 1));
    }
    @Test void highRiskEventCreatesOneNoticePerParticipantWithoutBlocking() throws Exception {
        long id = conversation();
        var message = messages.send(id, "正常消息");
        var event = new com.campusmarket.m10audit.AiAuditIntake.ConversationRiskDetected(
                id, MessageRiskEvent.sourceKey(id, message.id()));
        parallel(6, () -> { publisher.publishEvent(event); return true; });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND msg_type='system_notice'",
                Integer.class, id)).isEqualTo(2);
        assertThat(messages.history(id, null, null, 30).items()).anyMatch(m -> m.riskNotice());
        messages.send(id, "继续正常沟通");
        as(seller);
        assertThat(messages.history(id, null, null, 30).items()).anyMatch(m -> m.riskNotice());
        publisher.publishEvent(new com.campusmarket.m10audit.AiAuditIntake.ConversationRiskDetected(id, "invalid"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND msg_type='system_notice'",
                Integer.class, id)).isEqualTo(2);
    }
}
