package com.campusmarket.m10audit;

import com.campusmarket.m05message.service.MessageRiskRedactor;
import com.campusmarket.m05message.service.ConversationRiskListener;
import com.campusmarket.m05message.service.MessageRiskEvent;
import com.campusmarket.m05message.repository.MessageRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

/** Explicit local opt-in. Uses only synthetic audit keys in the isolated database. */
@EnabledIfEnvironmentVariable(named="M05_MYSQL_ACCEPTANCE", matches="true")
class M05MySqlAuditAcceptanceTest {
    @Test void privacyDuplicateAndRollback() throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cross_test(?:\\?.*)?"))
            throw new IllegalStateException("Isolated test database required");
        var ds = new DriverManagerDataSource(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        var jdbc = new JdbcTemplate(ds);
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        long conversation = jdbc.queryForObject(
                "SELECT MAX(id) FROM conversation WHERE item_title LIKE 'M05 audit %'", Long.class);
        String key = "acceptance:" + UUID.randomUUID();
        var messages = new MessageRepository(jdbc);
        long buyer = jdbc.queryForObject("SELECT buyer_id FROM conversation WHERE id=?", Long.class, conversation);
        var rollback = new java.util.concurrent.atomic.AtomicReference<String>();
        var captured = new CopyOnWriteArrayList<String>();
        var events = new CopyOnWriteArrayList<Object>();
        var model = new LocalAuditModel("success") {
            @Override public Result inspect(AiAuditIntake.Target target, String text, List<String> images) throws InterruptedException {
                captured.add(text);
                return super.inspect(target, text, images);
            }
        };
        var intake = new AsyncAiAuditIntake(model, new AiAuditRepository(jdbc), events::add);
        String clean = new MessageRiskRedactor().redact(
                "张三 test@example.edu.cn 13800138000 password:secret123", List.of("张三"));
        try {
            tx.executeWithoutResult(s -> {
                var message = messages.send(conversation, buyer, "M05 synthetic rollback probe", java.time.Instant.now());
                String source = MessageRiskEvent.sourceKey(conversation, message.id());
                rollback.set(source);
                intake.submit(AiAuditIntake.Target.conversation, conversation, source, clean, List.of());
                s.setRollbackOnly();
            });
            tx.executeWithoutResult(s -> {
                intake.submit(AiAuditIntake.Target.conversation, conversation, key, clean, List.of());
                intake.submit(AiAuditIntake.Target.conversation, conversation, key, clean, List.of());
            });
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (events.isEmpty() && System.nanoTime() < deadline) {
                intake.deliverConversationRisks();
                Thread.sleep(25);
            }
            assertThat(captured).hasSize(1);
            assertThat(captured.get(0)).doesNotContain("张三", "test@example.edu.cn", "13800138000", "secret123");
            assertThat(events).hasSize(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_id=? AND source_key=? AND status='success'",
                    Integer.class, conversation, key)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_id=? AND source_key=?",
                    Integer.class, conversation, rollback.get())).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE event_key LIKE ?",
                    Integer.class, "m05-risk:" + rollback.get() + ":%")).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE source_key=? AND (summary LIKE '%test@example.edu.cn%' OR summary LIKE '%13800138000%' OR summary LIKE '%张三%' OR summary LIKE '%secret123%')",
                    Integer.class, key)).isZero();
            var listener = new ConversationRiskListener(messages, Clock.systemUTC());
            tx.executeWithoutResult(s -> {
                var message = messages.send(conversation, buyer, "M05 synthetic event probe", java.time.Instant.now());
                String noticeSource = MessageRiskEvent.sourceKey(conversation, message.id());
                var event = new AiAuditIntake.ConversationRiskDetected(conversation, noticeSource);
                listener.onRisk(event);
                listener.onRisk(event);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE ?",
                        Integer.class, conversation, "m05-risk:" + noticeSource + ":%")).isEqualTo(2);
                s.setRollbackOnly();
            });
        } finally { intake.stop(); }
    }
}
