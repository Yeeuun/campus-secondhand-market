package com.campusmarket.m10audit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m08admin.service.AdminActorResolver;
import com.campusmarket.m08admin.service.AdminApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

class AiAuditFlowTest {
    private AiAuditRepository records;
    private TransactionTemplate transactions;
    private ApplicationEventPublisher events;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(dataSource);
        String migration = Files.readString(Path.of("../database/migrations/V011__m10_ai_audit_record.sql"));
        jdbc.execute(migration.replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        AuditDeliveryTestSchema.apply(jdbc);
        records = new AiAuditRepository(jdbc);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        events = mock(ApplicationEventPublisher.class);
    }

    @Test
    void committedSourcesAreAuditedOnceAndRollbackIsIgnored() throws Exception {
        var service = new AsyncAiAuditIntake(new LocalAuditModel("success"), records, events);
        try {
            transactions.executeWithoutResult(tx -> {
                service.submit(AiAuditIntake.Target.item, 1, "v1", "", List.of());
                tx.setRollbackOnly();
            });
            transactions.executeWithoutResult(tx -> {
                service.submit(AiAuditIntake.Target.item, 2, "v1", "", List.of());
                service.submit(AiAuditIntake.Target.report, 3, "submitted", "", List.of());
                service.submit(AiAuditIntake.Target.conversation, 4, "event1", "", List.of());
                service.submit(AiAuditIntake.Target.conversation, 4, "event1", "", List.of());
                assertTrue(records.list().isEmpty());
            });
            await(() -> records.list().size() >= 3 && records.list().stream()
                    .noneMatch(row -> "pending".equals(row.status())), 3);
            assertEquals(List.of(4L, 3L, 2L), records.list().stream().map(AiAuditRecord::targetId).toList());
            service.deliverConversationRisks();
            verify(events).publishEvent(new AiAuditIntake.ConversationRiskDetected(4, "event1"));
        } finally {
            service.stop();
        }
    }

    @Test
    void modelTimeoutBecomesManualReviewAndDuplicateReviewWritesOneAudit() throws Exception {
        var service = new AsyncAiAuditIntake(new LocalAuditModel("timeout"), records, events);
        try {
            service.submit(AiAuditIntake.Target.conversation, 4, "event1", "", List.of());
            await(() -> records.list().stream().anyMatch(row -> "degraded".equals(row.status())), 10);
            var row = records.list().get(0);
            assertNull(row.riskLevel());
            assertTrue(row.summary().contains("超时"));
            verifyNoInteractions(events);
            var actors = mock(AdminActorResolver.class);
            when(actors.requireAdminId()).thenReturn(9L);
            var log = mock(AuditLogRepository.class);
            var admin = new AiAuditAdminService(records, actors, log);
            transactions.executeWithoutResult(tx -> admin.reviewConversation(row.id(), "dismissed", "证据不足"));
            assertThrows(AdminApiException.class, () -> admin.reviewConversation(row.id(), "confirmed", "重复提交"));
            assertEquals(9L, records.list().get(0).reviewedBy());
            verify(log).append(9, "ai_audit", row.id(), "AI_CONVERSATION_RISK_DISMISSED", "证据不足");
            verifyNoMoreInteractions(log);
        } finally {
            service.stop();
        }
    }

    @Test
    void listenerFailureLeavesPersistedDeliveryForRetryAfterRestart() throws Exception {
        var event = new AiAuditIntake.ConversationRiskDetected(4, "m05:4:20");
        var service = new AsyncAiAuditIntake(new LocalAuditModel("success"), records, events);
        doThrow(new IllegalStateException("listener unavailable")).when(events).publishEvent(event);
        try {
            service.submit(AiAuditIntake.Target.conversation, 4, event.sourceKey(), "", List.of());
            await(() -> records.list().stream().anyMatch(row -> "success".equals(row.status())), 3);
            service.deliverConversationRisks();
            verify(events).publishEvent(event);
        } finally { service.stop(); }
        var pending = records.dueRiskDeliveries(java.time.LocalDateTime.of(9999, 1, 1, 0, 0));
        assertEquals(1, pending.size());
        records.rescheduleRiskDelivery(pending.get(0).id(), java.time.LocalDateTime.of(2000, 1, 1, 0, 0));
        var restarted = new AsyncAiAuditIntake(new LocalAuditModel("success"), records, events);
        try {
            doNothing().when(events).publishEvent(event);
            restarted.deliverConversationRisks();
            restarted.deliverConversationRisks();
            verify(events, times(2)).publishEvent(event);
            assertTrue(records.dueRiskDeliveries(java.time.LocalDateTime.of(9999, 1, 1, 0, 0)).isEmpty());
        } finally { restarted.stop(); }
    }

    private static void await(BooleanSupplier condition, int seconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(25);
        assertTrue(condition.getAsBoolean(), "AI audit result did not arrive in time");
    }
}
