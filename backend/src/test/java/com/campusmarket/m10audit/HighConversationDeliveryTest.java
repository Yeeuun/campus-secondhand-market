package com.campusmarket.m10audit;

import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import com.campusmarket.m05message.service.MessageService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

/** Full M05/M10 delivery using an isolated H2 database and a deterministic high model. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:m05m10high;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql,classpath:m05-m10-high-test-schema.sql",
        "m05.dev-items-enabled=false", "m05.risk.enabled=true",
        "m05.risk.threshold=3", "m05.risk.window-seconds=60", "m05.risk.cooldown-seconds=300",
        "m10.model.provider=local"
})
@ActiveProfiles("test")
@Import(HighConversationDeliveryTest.HighModelConfig.class)
class HighConversationDeliveryTest {
    @TestConfiguration
    static class HighModelConfig {
        @Bean @Primary AuditModel highModel() {
            return (target, text, images) -> new AuditModel.Result("high", "合成风险", "隔离测试", "review_conversation");
        }
        @Bean @Primary ItemMessagingQuery testItem() {
            return new ItemMessagingQuery() {
                public Item find(long id) { return new Item(id, 2, "合成教材", "on_sale"); }
                public Item lock(long id) { return find(id); }
            };
        }
    }

    @Autowired AccountRepository accounts;
    @Autowired MessageService messages;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationEventPublisher events;

    void as(long id) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CurrentUserService.Principal(id), null, List.of()));
    }
    int notices(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE 'm05-risk:%'",
                Integer.class, id);
    }

    @Test void highIsDeliveredOnceToBothAndExcludedFromUnread() throws Exception {
        // The fake item has seller id 2 in this fresh H2 database.
        var buyer = accounts.create("high-buyer-" + UUID.randomUUID() + "@mail.szpu.edu.cn", Instant.now());
        var seller = accounts.create("high-seller-" + UUID.randomUUID() + "@mail.szpu.edu.cn", Instant.now());
        assertThat(seller.id()).isEqualTo(2);
        try {
            as(buyer.id());
            long conversation = messages.create(777).id();
            messages.send(conversation, "微信");
            messages.send(conversation, "先款");
            var third = messages.send(conversation, "开房吗");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
            while (notices(conversation) < 2 && System.nanoTime() < deadline) Thread.sleep(50);
            assertThat(notices(conversation)).isEqualTo(2);
            String key = "m05:" + conversation + ":" + third.id();
            assertThat(jdbc.queryForObject("SELECT risk_level FROM ai_audit_record WHERE target_id=? AND source_key=?",
                    String.class, conversation, key)).isEqualTo("high");
            events.publishEvent(new AiAuditIntake.ConversationRiskDetected(conversation, key));
            events.publishEvent(new AiAuditIntake.ConversationRiskDetected(conversation, key));
            assertThat(notices(conversation)).isEqualTo(2);

            assertThat(messages.history(conversation, null, null, 30).items()).filteredOn(m -> m.riskNotice()).hasSize(1);
            assertThat(messages.list(null, 30).totalUnread()).isZero();
            as(seller.id());
            assertThat(messages.history(conversation, null, null, 30).items()).filteredOn(m -> m.riskNotice()).hasSize(1);
            assertThat(messages.list(null, 30).totalUnread()).isEqualTo(3);
            messages.read(conversation, third.id());
            assertThat(messages.list(null, 30).totalUnread()).isZero();
            // Re-fetch after read, as on a page refresh.
            assertThat(messages.history(conversation, null, null, 30).items()).filteredOn(m -> m.riskNotice()).hasSize(1);
        } finally { SecurityContextHolder.clearContext(); }
    }
}
