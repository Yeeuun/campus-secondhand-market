package com.campusmarket.m10audit;

import com.campusmarket.m07report.dto.ReportInput;
import com.campusmarket.m07report.repository.JdbcReportRepository;
import com.campusmarket.m07report.service.ReportService;
import com.campusmarket.m07report.service.TargetPort;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class M07ReportAuditAcceptanceTest {
    @Test
    void realReportsDeduplicateTimeoutAndRollback() throws Exception {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(ds);
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("m09-schema.sql")).execute(ds);
        jdbc.execute(Files.readString(Path.of("../database/migrations/V011__m10_ai_audit_record.sql"))
                .replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        AuditDeliveryTestSchema.apply(jdbc);
        var records = new AiAuditRepository(jdbc);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var success = spy(new AsyncAiAuditIntake(new LocalAuditModel("success"), records, mock(ApplicationEventPublisher.class)));
        var timeout = new AsyncAiAuditIntake(new LocalAuditModel("timeout"), records, mock(ApplicationEventPublisher.class));
        var targets = mock(TargetPort.class);
        var reports = new ReportService(new JdbcReportRepository(jdbc), targets, Clock.systemUTC(), success);
        try {
            var input = new ReportInput("item", 42L, null, "false_information", "商品描述不符 联系微信 abc12345 电话13812345678 邮箱a@example.com token=secret");
            var first = tx.execute(s -> {
                var result = reports.submitResult(7, input);
                assertTrue(records.list().isEmpty());
                return result;
            });
            assertFalse(first.duplicate());
            var duplicate = tx.execute(s -> reports.submitResult(7, input));
            assertTrue(duplicate.duplicate());
            assertEquals(first.report().id(), duplicate.report().id());
            await(() -> records.list().size() == 1 && "success".equals(records.list().get(0).status()));
            assertEquals("report-submit-" + first.report().id(), jdbc.queryForObject(
                    "SELECT source_key FROM ai_audit_record WHERE target_type='report' AND target_id=?", String.class, first.report().id()));
            assertEquals(first.report().id(), records.list().get(0).targetId());
            verify(success, times(1)).submit(eq(AiAuditIntake.Target.report), eq(first.report().id()),
                    eq("report-submit-" + first.report().id()), argThat(text -> text.contains("商品描述不符")
                            && !text.contains("abc12345") && !text.contains("13812345678")
                            && !text.contains("a@example.com") && !text.contains("secret")), eq(java.util.List.of()));

            var slowReports = new ReportService(new JdbcReportRepository(jdbc), targets, Clock.systemUTC(), timeout);
            long start = System.nanoTime();
            var second = tx.execute(s -> slowReports.submitResult(7,
                    new ReportInput("item", 43L, null, "other", "需要人工核实")));
            assertTrue(System.nanoTime() - start < 2_000_000_000L);
            await(() -> records.list().stream().anyMatch(r -> r.targetId() == second.report().id() && "degraded".equals(r.status())));
            var degraded = records.list().stream().filter(r -> r.targetId() == second.report().id()).findFirst().orElseThrow();
            assertTrue(degraded.summary().contains("超时"));
            assertNull(degraded.reviewDecision());
            assertEquals("manual_review", degraded.suggestion());
            assertEquals("pending", second.report().status());
            tx.executeWithoutResult(s -> {
                reports.submitResult(7, new ReportInput("item", 44L, null, "other", "回滚举报"));
                s.setRollbackOnly();
            });
            Thread.sleep(200);
            assertEquals(2, records.list().size());
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM report", Integer.class));
            System.out.printf("M07 acceptance: success report=%d, duplicate=%d, timeout report=%d, audit rows=2%n",
                    first.report().id(), duplicate.report().id(), second.report().id());
        } finally { success.stop(); timeout.stop(); }
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + 12_000_000_000L;
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(25);
        assertTrue(condition.getAsBoolean(), "Audit result did not arrive");
    }
}
