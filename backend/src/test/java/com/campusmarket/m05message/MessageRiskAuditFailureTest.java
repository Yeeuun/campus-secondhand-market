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
        "spring.datasource.url=jdbc:h2:mem:m05auditfailure;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql",
        "m05.dev-items-enabled=false", "m05.risk.enabled=true", "m10.local-model.mode=failure"})
@ActiveProfiles("test") @AutoConfigureMockMvc @Import(MessageAcceptance.Support.class)
class MessageRiskAuditFailureTest extends MessageAcceptance {
    @BeforeEach void auditSchema() throws Exception {
        String sql = Files.readString(Path.of("../database/migrations/V011__m10_ai_audit_record.sql"));
        jdbc.execute(sql.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ")
                .replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        com.campusmarket.m10audit.AuditDeliveryTestSchema.apply(jdbc);
    }
    @Test void modelFailureDoesNotUndoMessages() throws Exception {
        long id = conversation();
        messages.send(id, "私聊"); messages.send(id, "私聊"); messages.send(id, "私聊");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        int degraded;
        do {
            degraded = jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_id=? AND status='degraded'",
                    Integer.class, id);
            if (degraded > 0) break;
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        assertThat(degraded).isEqualTo(1);
        assertThat(messages.history(id, null, null, 30).items()).hasSize(3);
    }
}
