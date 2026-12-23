package com.campusmarket.m10audit;

import com.campusmarket.m05message.repository.MessageRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Real HTTP/MySQL acceptance. The spy fails only the synthetic conversation's first delivery. */
@EnabledIfEnvironmentVariable(named = "AE_MYSQL_ACCEPTANCE", matches = "true")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "spring.sql.init.mode=never",
        "m05.risk.enabled=true", "m10.local-model.mode=success",
        "m01.mock-mail-enabled=true", "m01.smtp.enabled=false",
        "m01.mock-mailbox-dir=./target/ae-http-mailbox", "campusmarket.upload-dir=./target/ae-http-uploads"})
class AERecoveryMySqlHttpTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        String url = System.getenv("AE_MYSQL_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cross_test(?:\\?.*)?"))
            throw new IllegalStateException("Only campus_market_cross_test is allowed");
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv("AE_MYSQL_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("AE_MYSQL_PASSWORD"));
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired ApplicationEventPublisher events;
    @MockitoSpyBean MessageRepository messages;

    record Result(int status, JsonNode body) {}
    final class Session {
        final HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String csrf;
        Result call(String method, String path, Object body) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(10)).header("Accept", "application/json");
            if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
            if (body != null) request.header("Content-Type", "application/json");
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Result(response.statusCode(), json.readTree(response.body()));
        }
        void csrf() throws Exception {
            var result = call("GET", "/api/v1/auth/csrf", null);
            assertThat(result.status()).isEqualTo(200);
            csrf = result.body().path("data").path("token").asText();
            assertThat(csrf).isNotBlank();
        }
        long login() throws Exception {
            String email = "ae-http-" + UUID.randomUUID() + "@mail.szpu.edu.cn";
            csrf();
            assertThat(call("POST", "/api/v1/auth/code", java.util.Map.of("email", email)).status()).isEqualTo(200);
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(email.getBytes(StandardCharsets.UTF_8)));
            String code = Files.readString(Path.of("target/ae-http-mailbox", hash + ".txt")).lines()
                    .filter(line -> line.startsWith("Code: ")).findFirst().orElseThrow().substring(6);
            var result = call("POST", "/api/v1/auth/login", java.util.Map.of("email", email, "code", code));
            assertThat(result.status()).isEqualTo(200);
            csrf();
            return result.body().path("data").path("userId").asLong();
        }
    }

    long count(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }
    long item(long seller) {
        long category = jdbc.queryForObject("SELECT MIN(id) FROM category", Long.class);
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO item(seller_id,category_id,title,price,\u0060condition\u0060,description,status,audit_status) VALUES(?,?,?,10.00,1,?,'on_sale','pending')",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, seller); statement.setLong(2, category);
            statement.setString(3, "AE synthetic item"); statement.setString(4, "AE isolated acceptance");
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    @Test void failedListenerIsRetriedByMaintenance() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        var buyer = new Session(); var seller = new Session();
        long buyerId = buyer.login(), sellerId = seller.login(), itemId = item(sellerId);
        var created = buyer.call("POST", "/api/v1/conversations", java.util.Map.of("itemId", itemId));
        assertThat(created.status()).isEqualTo(200);
        long conversation = created.body().path("data").path("id").asLong();
        assertThat(conversation).isPositive();
        var failed = new AtomicBoolean();
        var attempts = new AtomicInteger();
        var auditAtFailure = new AtomicLong(-1);
        var noticesAtFailure = new AtomicLong(-1);
        doAnswer(invocation -> {
            long noticeConversation = invocation.getArgument(0);
            if (noticeConversation == conversation) {
                attempts.incrementAndGet();
                if (failed.compareAndSet(false, true)) {
                    String eventKey = invocation.getArgument(2);
                    String sourceKey = eventKey.substring("m05-risk:".length(), eventKey.lastIndexOf(':'));
                    auditAtFailure.set(count("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='conversation' AND target_id=? AND source_key=? AND status='success' AND risk_level='high'", conversation, sourceKey));
                    noticesAtFailure.set(count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE ?", conversation, "m05-risk:" + sourceKey + ":%"));
                    throw new IllegalStateException("Synthetic notice write failure");
                }
            }
            return invocation.callRealMethod();
        }).when(messages).notice(eq(conversation), anyLong(), anyString(), anyString(), any());
        String path = "/api/v1/conversations/" + conversation + "/messages";
        assertThat(buyer.call("POST", path, java.util.Map.of("content", "普通消息")).status()).isEqualTo(200);
        assertThat(buyer.call("POST", path, java.util.Map.of("content", "废物")).status()).isEqualTo(400);
        for (int i = 0; i < 3; i++)
            assertThat(buyer.call("POST", path, java.util.Map.of("content", "私聊")).status()).isEqualTo(200);
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(40);
        while (System.nanoTime() < deadline) {
            if (attempts.get() >= 2 && count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE 'm05-risk:%'", conversation) == 2) break;
            Thread.sleep(100);
        }
        assertThat(failed).isTrue();
        assertThat(auditAtFailure.get()).isEqualTo(1);
        assertThat(noticesAtFailure.get()).isZero();
        assertThat(attempts.get()).isGreaterThanOrEqualTo(3);
        String key = jdbc.queryForObject("SELECT source_key FROM ai_audit_record WHERE target_type='conversation' AND target_id=?", String.class, conversation);
        events.publishEvent(new AiAuditIntake.ConversationRiskDetected(conversation, key));
        assertThat(count("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='conversation' AND target_id=?", conversation)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE ?", conversation, "m05-risk:" + key + ":%")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='conversation' AND target_id=? AND risk_delivery_due_at IS NOT NULL", conversation)).isZero();
        assertThat(buyer.call("GET", path, null).status()).isEqualTo(200);
        assertThat(seller.call("GET", path, null).status()).isEqualTo(200);
        System.out.println("AE real HTTP/MySQL recovery passed; synthetic conversation=" + conversation
                + ", buyer=" + buyerId + ", seller=" + sellerId + ", delivery attempts=" + attempts.get());
    }
}
