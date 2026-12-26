package com.campusmarket.m11notification;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.service.ItemService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.math.BigDecimal;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

/** Opt-in real HTTP and MySQL test. Only the isolated campus_market_cross_test is accepted. */
@EnabledIfEnvironmentVariable(named = "M11_MYSQL_ACCEPTANCE", matches = "true")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1", "spring.sql.init.mode=never",
        "m01.mock-mailbox-dir=./target/m11-http-mailbox", "campusmarket.upload-dir=./target/m11-http-uploads"})
class NotificationMySqlHttpAcceptanceTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        String url = System.getenv("M11_MYSQL_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cross_test(?:\\?.*)?"))
            throw new IllegalStateException("Only campus_market_cross_test is allowed");
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv("M11_MYSQL_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("M11_MYSQL_PASSWORD"));
        properties.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired NotificationService service;
    @Autowired ItemService items;
    @Autowired UserDirectoryService users;
    @Autowired ObjectMapper json;

    record Result(int status, JsonNode body) {}
    final class SessionClient {
        final HttpClient client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).build();
        String csrf;
        Result call(String method, String path, String body, boolean token) throws Exception {
            var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(10)).header("Accept", "application/json");
            if (body != null) builder.header("Content-Type", "application/json");
            if (token && csrf != null) builder.header("X-CSRF-TOKEN", csrf);
            builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Result(response.statusCode(), json.readTree(response.body()));
        }
        void refreshCsrf() throws Exception {
            var result = call("GET", "/api/v1/auth/csrf", null, false);
            assertThat(result.status()).isEqualTo(200);
            csrf = result.body().path("data").path("token").asText();
            assertThat(csrf).isNotBlank();
        }
        long login() throws Exception {
            String email = "m11-http-" + UUID.randomUUID() + "@mail.szpu.edu.cn";
            refreshCsrf();
            assertThat(call("POST", "/api/v1/auth/code", "{\"email\":\"" + email + "\"}", true).status()).isEqualTo(200);
            String fileName = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(email.getBytes(StandardCharsets.UTF_8))) + ".txt";
            String mailbox = Files.readString(Path.of("target/m11-http-mailbox", fileName));
            String code = mailbox.lines().filter(line -> line.startsWith("Code: ")).findFirst().orElseThrow().substring(6);
            var login = call("POST", "/api/v1/auth/login",
                    "{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}", true);
            assertThat(login.status()).isEqualTo(200);
            refreshCsrf();
            return login.body().path("data").path("userId").asLong();
        }
    }

    boolean notify(long recipient, long seller, long itemId) {
        return tx.execute(status -> service.notifySubscriptionMatch(recipient, seller, itemId, "M11 合成教材"));
    }
    long rows(long recipient, long itemId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_notification WHERE user_id=? AND type='subscription_match' AND ref_id=?",
                Long.class, recipient, itemId);
    }
    long item(long seller) {
        long category = jdbc.queryForObject("SELECT MIN(id) FROM category", Long.class);
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO item(seller_id,category_id,title,price,`condition`,description,status,audit_status) VALUES(?,?,?,10.00,1,?,'on_sale','pending')",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, seller); statement.setLong(2, category);
            statement.setString(3, "M11 合成教材"); statement.setString(4, "M11 isolated acceptance");
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    @Test void tcP211BatchMysql() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        var buyer = new SessionClient(); var seller = new SessionClient(); var other = new SessionClient();
        long buyerId = buyer.login(), sellerId = seller.login(), otherId = other.login();
        long itemId = item(sellerId);
        var ids = List.of(buyerId, otherId, buyerId, sellerId, Long.MAX_VALUE);
        tx.executeWithoutResult(status -> {
            assertThat(service.notifySubscriptionMatches(sellerId, itemId, "批量测试", List.of())).isZero();
            assertThat(service.notifySubscriptionMatches(sellerId, itemId, "批量测试", ids)).isEqualTo(2);
            status.setRollbackOnly();
        });
        assertThat(rows(buyerId, itemId)).isZero();
        assertThat(buyer.call("POST", "/api/v1/blocks", "{\"blockedId\":" + sellerId + "}", true).status()).isEqualTo(200);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var task = (java.util.concurrent.Callable<Integer>) () -> {
                start.await();
                return tx.execute(status -> service.notifySubscriptionMatches(sellerId, itemId, "批量测试", ids));
            };
            var a = pool.submit(task); var b = pool.submit(task); start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(1, 0);
        } finally { pool.shutdownNow(); }
        assertThat(rows(buyerId, itemId)).isZero();
        assertThat(rows(otherId, itemId)).isEqualTo(1);
        assertThat(buyer.call("DELETE", "/api/v1/blocks/" + sellerId, null, true).status()).isEqualTo(200);
        assertThat(seller.call("POST", "/api/v1/blocks", "{\"blockedId\":" + buyerId + "}", true).status()).isEqualTo(200);
        int blockedCount = tx.execute(status -> service.notifySubscriptionMatches(sellerId, itemId, "批量测试", ids));
        assertThat(blockedCount).isZero();
        assertThat(seller.call("DELETE", "/api/v1/blocks/" + buyerId, null, true).status()).isEqualTo(200);
        int restoredCount = tx.execute(status -> service.notifySubscriptionMatches(sellerId, itemId, "批量测试", ids));
        assertThat(restoredCount).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversation WHERE item_id=?", Long.class, itemId)).isZero();
        System.out.println("M11 batch MySQL acceptance passed; synthetic item=" + itemId);
    }

    @Test void tcP211MysqlRealHttpAndSyntheticMatch() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='user_notification'", Long.class)).isEqualTo(1);
        var buyer = new SessionClient(); var seller = new SessionClient(); var other = new SessionClient();
        long buyerId = buyer.login(), sellerId = seller.login(), otherId = other.login();
        long itemId = item(sellerId);
        assertThat(buyer.call("GET", "/api/v1/notifications", null, false).status()).isEqualTo(200);
        assertThat(new SessionClient().call("GET", "/api/v1/notifications", null, false).status()).isEqualTo(401);
        assertThat(notify(sellerId, sellerId, itemId)).isFalse();
        assertThat(notify(buyerId, sellerId, itemId)).isTrue();
        assertThat(notify(buyerId, sellerId, itemId)).isFalse(); // two matched keywords, one item
        assertThat(rows(buyerId, itemId)).isEqualTo(1);
        assertThat(notify(otherId, sellerId, itemId)).isTrue(); // another recipient remains independent
        assertThat(rows(otherId, itemId)).isEqualTo(1);

        long concurrentItem = itemId + 1000000;
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try {
            var task = (java.util.concurrent.Callable<Boolean>) () -> { ready.countDown(); start.await(); return notify(buyerId, sellerId, concurrentItem); };
            var first = pool.submit(task); var second = pool.submit(task);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue(); start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(rows(buyerId, concurrentItem)).isEqualTo(1);
        } finally { pool.shutdownNow(); }

        long rollbackRef = itemId + 1000001;
        tx.executeWithoutResult(status -> {
            service.notifySubscriptionMatch(buyerId, sellerId, rollbackRef, "M11 回滚商品");
            status.setRollbackOnly();
        });
        assertThat(rows(buyerId, rollbackRef)).isZero();

        var block = buyer.call("POST", "/api/v1/blocks", "{\"blockedId\":" + sellerId + "}", true);
        assertThat(block.status()).isEqualTo(200);
        assertThat(notify(buyerId, sellerId, itemId + 1000002)).isFalse();
        assertThat(buyer.call("DELETE", "/api/v1/blocks/" + sellerId, null, true).status()).isEqualTo(200);
        assertThat(seller.call("POST", "/api/v1/blocks", "{\"blockedId\":" + buyerId + "}", true).status()).isEqualTo(200);
        assertThat(notify(buyerId, sellerId, itemId + 1000003)).isFalse();
        assertThat(seller.call("DELETE", "/api/v1/blocks/" + buyerId, null, true).status()).isEqualTo(200);
        assertThat(notify(buyerId, sellerId, itemId + 1000004)).isTrue();

        var page = buyer.call("GET", "/api/v1/notifications?limit=1", null, false);
        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body().path("data").path("items").size()).isEqualTo(1);
        assertThat(page.body().path("data").path("unreadCount").asLong()).isEqualTo(3);
        long before = page.body().path("data").path("nextBeforeId").asLong();
        assertThat(buyer.call("GET", "/api/v1/notifications?limit=1&beforeId=" + before, null, false)
                .body().path("data").path("items").size()).isEqualTo(1);
        long notificationId = page.body().path("data").path("items").get(0).path("id").asLong();
        assertThat(buyer.call("PUT", "/api/v1/notifications/" + notificationId + "/read", null, false).status()).isEqualTo(403);
        assertThat(other.call("PUT", "/api/v1/notifications/" + notificationId + "/read", null, true).status()).isEqualTo(404);
        assertThat(buyer.call("PUT", "/api/v1/notifications/" + notificationId + "/read", null, true).status()).isEqualTo(200);
        assertThat(buyer.call("PUT", "/api/v1/notifications/" + notificationId + "/read", null, true).status()).isEqualTo(200);
        assertThat(buyer.call("GET", "/api/v1/notifications", null, false).body().path("data").path("unreadCount").asLong()).isEqualTo(2);
        assertThat(buyer.call("PUT", "/api/v1/notifications/read-all", null, true).body().path("data").asInt()).isEqualTo(2);
        assertThat(buyer.call("GET", "/api/v1/notifications", null, false).body().path("data").path("unreadCount").asLong()).isZero();
        assertThat(other.call("GET", "/api/v1/notifications", null, false).body().path("data").path("unreadCount").asLong()).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversation WHERE item_id=?", Long.class, itemId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message m JOIN conversation c ON c.id=m.conversation_id WHERE c.item_id=?", Long.class, itemId)).isZero();
        assertThat(buyer.call("GET", "/api/v1/items/" + itemId, null, false).status()).isEqualTo(200);
        jdbc.update("UPDATE item SET status='off_shelf',off_shelf_source='seller' WHERE id=?", itemId);
        var unavailable = buyer.call("GET", "/api/v1/items/" + itemId, null, false);
        assertThat(unavailable.status()).isIn(200, 403, 404);
        assertThat(seller.call("GET", "/api/v1/items/" + itemId, null, false).status()).isEqualTo(200);
        assertThat(buyer.call("GET", "/api/v1/notifications", null, false).body().path("data").path("items").size()).isGreaterThan(0);
        System.out.println("M11 isolated MySQL HTTP acceptance: synthetic item=" + itemId +
                ", buyer notifications=3, other notifications=1, item detail after off_shelf=" + unavailable.status());
    }

    @Test void tcABRealPublishAndWantedContact() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("campus_market_cross_test");
        var buyer = new SessionClient(); var seller = new SessionClient();
        long buyerId = buyer.login(), sellerId = seller.login();
        long category = jdbc.queryForObject("SELECT MIN(id) FROM category", Long.class);
        String first = "{\"keyword\":\"高数\",\"enabled\":true}";
        String second = "{\"keyword\":\"教材\",\"enabled\":true}";
        var sub1 = buyer.call("POST", "/api/v1/subscriptions", first, true);
        var sub2 = buyer.call("POST", "/api/v1/subscriptions", second, true);
        assertThat(sub1.status()).isEqualTo(200);
        assertThat(sub2.status()).isEqualTo(200);
        long subId = sub1.body().path("data").path("id").asLong();
        assertThat(buyer.call("GET", "/api/v1/subscriptions", null, false).body().path("data").size()).isGreaterThanOrEqualTo(2);
        String itemBody = "{\"title\":\"高数教材\",\"categoryId\":" + category
                + ",\"price\":10.00,\"condition\":2,\"description\":\"合成联调商品\",\"imageUrls\":[\"/uploads/202612/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.jpg\"]}";
        long conversationsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM conversation", Long.class);
        var published = seller.call("POST", "/api/v1/items", itemBody, true);
        assertThat(published.status()).isEqualTo(200);
        long itemId = published.body().path("data").path("id").asLong();
        assertThat(itemId).isPositive();
        assertThat(rows(buyerId, itemId)).isEqualTo(1);
        assertThat(rows(sellerId, itemId)).isZero();
        var page = buyer.call("GET", "/api/v1/notifications", null, false);
        assertThat(page.status()).isEqualTo(200);
        assertThat(page.body().path("data").path("items").toString()).contains("\"refId\":" + itemId);
        assertThat(buyer.call("GET", "/api/v1/items/" + itemId, null, false).status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversation", Long.class)).isEqualTo(conversationsBefore);
        assertThat(seller.call("PUT", "/api/v1/items/" + itemId, itemBody, true).status()).isEqualTo(200);
        assertThat(rows(buyerId, itemId)).isEqualTo(1);
        assertThat(seller.call("PUT", "/api/v1/items/" + itemId + "/status", "{\"action\":\"off_shelf\"}", true).status()).isEqualTo(200);
        assertThat(seller.call("PUT", "/api/v1/items/" + itemId + "/status", "{\"action\":\"on_shelf\"}", true).status()).isEqualTo(200);
        assertThat(rows(buyerId, itemId)).isEqualTo(1);
        assertThat(buyer.call("POST", "/api/v1/blocks", "{\"blockedId\":" + sellerId + "}", true).status()).isEqualTo(200);
        var buyerBlockedPublish = seller.call("POST", "/api/v1/items", itemBody, true);
        assertThat(buyerBlockedPublish.status()).isEqualTo(200);
        long buyerBlockedItem = buyerBlockedPublish.body().path("data").path("id").asLong();
        assertThat(rows(buyerId, buyerBlockedItem)).isZero();
        assertThat(buyer.call("DELETE", "/api/v1/blocks/" + sellerId, null, true).status()).isEqualTo(200);
        assertThat(seller.call("POST", "/api/v1/blocks", "{\"blockedId\":" + buyerId + "}", true).status()).isEqualTo(200);
        var sellerBlockedPublish = seller.call("POST", "/api/v1/items", itemBody, true);
        assertThat(sellerBlockedPublish.status()).isEqualTo(200);
        long sellerBlockedItem = sellerBlockedPublish.body().path("data").path("id").asLong();
        assertThat(rows(buyerId, sellerBlockedItem)).isZero();
        assertThat(seller.call("DELETE", "/api/v1/blocks/" + buyerId, null, true).status()).isEqualTo(200);
        var rollbackRequest = new ItemSaveRequest("高数教材回滚", category, new BigDecimal("10.00"), 2,
                "合成回滚商品", List.of("/uploads/202612/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.jpg"));
        long rolledBackItem = tx.execute(status -> {
            long id = items.publishWithKeywords(rollbackRequest, sellerId, List.of()).id();
            status.setRollbackOnly();
            return id;
        });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id=?", Long.class, rolledBackItem)).isZero();
        assertThat(rows(buyerId, rolledBackItem)).isZero();
        assertThat(buyer.call("DELETE", "/api/v1/subscriptions/" + subId, null, true).status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM keyword_subscription WHERE id=?", Long.class, subId)).isZero();
        String wantedBody = "{\"title\":\"求购高数教材\",\"categoryId\":" + category
                + ",\"maxPrice\":30.00,\"description\":\"合成求购\",\"conditionExpectation\":2}";
        var wanted = buyer.call("POST", "/api/v1/wanted-posts", wantedBody, true);
        assertThat(wanted.status()).isEqualTo(200);
        long wantedId = wanted.body().path("data").path("id").asLong();
        assertThat(seller.call("GET", "/api/v1/wanted-posts/" + wantedId, null, false).status()).isEqualTo(200);
        var contact = seller.call("POST", "/api/v1/wanted-posts/" + wantedId + "/contact", null, true);
        assertThat(contact.status()).isEqualTo(200);
        long conversationId = contact.body().path("data").path("conversationId").asLong();
        assertThat(conversationId).isPositive();
        assertThat(jdbc.queryForObject("SELECT item_id FROM conversation WHERE id=?", Long.class, conversationId)).isEqualTo(-wantedId);
        System.out.println("AB real HTTP/MySQL passed; item=" + itemId + ", wanted=" + wantedId + ", conversation=" + conversationId);
    }
}
