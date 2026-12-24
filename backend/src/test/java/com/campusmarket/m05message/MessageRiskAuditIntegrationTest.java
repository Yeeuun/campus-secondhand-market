package com.campusmarket.m05message;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:m05audit;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql",
        "m05.dev-items-enabled=false", "m05.risk.enabled=true", "m10.local-model.mode=success"})
@ActiveProfiles("test") @AutoConfigureMockMvc @Import(MessageAcceptance.Support.class)
class MessageRiskAuditIntegrationTest extends MessageAcceptance {
    @BeforeEach void auditSchema() throws Exception {
        String sql = Files.readString(Path.of("../database/migrations/V011__m10_ai_audit_record.sql"));
        jdbc.execute(sql.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ")
                .replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        com.campusmarket.m10audit.AuditDeliveryTestSchema.apply(jdbc);
    }
    @Test void realIntakeProducesHighRiskNoticeAfterCommit() throws Exception {
        long id = conversation();
        transaction.executeWithoutResult(status -> {
            messages.send(id, "私聊");
            messages.send(id, "私聊");
            messages.send(id, "私聊");
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='conversation' AND target_id=?",
                Integer.class, id)).isZero();
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        messages.send(id, "私聊");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        int notices;
        do {
            notices = jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND msg_type='system_notice'",
                    Integer.class, id);
            if (notices == 2) break;
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        assertThat(notices).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='conversation' AND target_id=? AND risk_level='high'",
                Integer.class, id)).isEqualTo(1);
    }
}
