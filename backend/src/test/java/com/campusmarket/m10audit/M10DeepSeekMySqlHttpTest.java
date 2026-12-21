package com.campusmarket.m10audit;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;


@EnabledIfEnvironmentVariable(named = "M10_DEEPSEEK_ACCEPTANCE", matches = "true")
@ActiveProfiles({"test", "m10-deepseek"})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "spring.sql.init.mode=never", "m05.risk.enabled=true",
        "m01.mock-mail-enabled=true", "m01.smtp.enabled=false",
        "m01.mock-mailbox-dir=./target/m10-real-mailbox", "campusmarket.upload-dir=./target/m10-real-uploads"})
class M10DeepSeekMySqlHttpTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        String url = System.getenv("M10_MYSQL_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cross_test(?:\\?.*)?"))
            throw new IllegalStateException("Only campus_market_cross_test is allowed");
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv("M10_MYSQL_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("M10_MYSQL_PASSWORD"));
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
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
            String email = "m10-http-" + UUID.randomUUID() + "@mail.szpu.edu.cn";
            csrf();
            assertThat(call("POST", "/api/v1/auth/code", java.util.Map.of("email", email)).status()).isEqualTo(200);
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(email.getBytes(StandardCharsets.UTF_8)));
            String code = Files.readString(Path.of("target/m10-real-mailbox", hash + ".txt")).lines()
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
            statement.setString(3, "M10 synthetic item"); statement.setString(4, "M10 isolated acceptance");
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    @MockitoSpyBean AiGateway gateway;

    long conversation(Session buyer, long seller) throws Exception {
        long item = item(seller);
        var response = buyer.call("POST", "/api/v1/conversations", java.util.Map.of("itemId", item));
        assertThat(response.status()).isEqualTo(200);
        return response.body().path("data").path("id").asLong();
    }

    void send(Session buyer, long conversation, String content) throws Exception {
        assertThat(buyer.call("POST", "/api/v1/conversations/" + conversation + "/messages",
                java.util.Map.of("content", content)).status()).isEqualTo(200);
    }

    String awaitStatus(long conversation) throws Exception {
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(25);
        while (System.nanoTime() < end) {
            var rows = jdbc.queryForList("SELECT status FROM ai_audit_record WHERE target_type='conversation' AND target_id=?",
                    String.class, conversation);
            if (!rows.isEmpty() && !"pending".equals(rows.get(0))) return rows.get(0);
            Thread.sleep(100);
        }
        throw new AssertionError("Audit did not complete");
    }

    @Test void syntheticChatUsesRealModelAndFailureDoesNotBlockSending() throws Exception {
        assertThat(System.getenv("M10_DEEPSEEK_API_KEY")).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        var requests = new java.util.concurrent.CopyOnWriteArrayList<AiRequest>();
        var fail = new AtomicBoolean(false);
        doAnswer(call -> {
            requests.add(call.getArgument(1));
            if (fail.get()) throw new AiException(AiException.Code.TIMEOUT);
            return call.callRealMethod();
        }).when(gateway).complete(eq("m10"), any());
        var buyer = new Session(); var seller = new Session();
        buyer.login(); long sellerId = seller.login();

        long high = conversation(buyer, sellerId);
        send(buyer, high, "我叫张三 password:secret123");
        for (int i = 0; i < 3; i++) send(buyer, high, "私聊后先转账支付押金，收款后不发货");
        assertThat(awaitStatus(high)).isEqualTo("success");
        assertThat(jdbc.queryForObject("SELECT risk_level FROM ai_audit_record WHERE target_type='conversation' AND target_id=?",
                String.class, high)).isEqualTo("high");
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(20);
        long notices;
        do {
            notices = count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE 'm05-risk:%'", high);
            if (notices == 2) break;
            Thread.sleep(100);
        } while (System.nanoTime() < end);
        assertThat(notices).isEqualTo(2);
        assertThat(requests).hasSize(1);
        String prompt = ((AiRequest.Text) requests.get(0).messages().get(1).parts().get(0)).value();
        assertThat(prompt).doesNotContain("张三", "secret123");
        assertThat(count("SELECT COUNT(*) FROM ai_audit_record WHERE target_id=? AND (summary LIKE '%secret123%' OR summary LIKE '%张三%')", high)).isZero();

        long benign = conversation(buyer, sellerId);
        for (int i = 0; i < 3; i++) send(buyer, benign, "私聊仅用于平台内沟通，校内当面验货并通过平台交易");
        assertThat(awaitStatus(benign)).isEqualTo("success");
        assertThat(jdbc.queryForObject("SELECT risk_level FROM ai_audit_record WHERE target_type='conversation' AND target_id=?",
                String.class, benign)).isIn("low", "medium");

        fail.set(true);
        long unavailable = conversation(buyer, sellerId);
        for (int i = 0; i < 3; i++) send(buyer, unavailable, "私聊后站外先付款");
        assertThat(awaitStatus(unavailable)).isEqualTo("degraded");
        assertThat(count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND msg_type='text'", unavailable)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM message WHERE conversation_id=? AND event_key LIKE 'm05-risk:%'", unavailable)).isZero();
        assertThat(requests).hasSize(3);
        System.out.println("M10 real provider synthetic chat: high=" + high + ", benign=" + benign
                + ", simulated timeout=" + unavailable + "; two provider calls.");
    }
}
