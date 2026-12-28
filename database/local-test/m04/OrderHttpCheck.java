import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderNoticePort;
import com.campusmarket.m04order.service.OrderIdentityPort;
import com.campusmarket.m04order.service.OrderItemPort;
import com.campusmarket.m04order.service.OrderConversationPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Test-only A/B substitutes. Never add this class to backend/src/main. */
public final class OrderHttpCheck {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final List<Long> CREATED = new ArrayList<>();
    private static int checks;
    private static String base;

    public static void main(String[] args) throws Exception {
        String url = required("DB_URL");
        if (!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev")) {
            throw new IllegalArgumentException("DB_URL must target the isolated M04 database");
        }
        String username = required("DB_USERNAME");
        String password = required("DB_PASSWORD");
        ConfigurableApplicationContext context = null;
        try {
            context = new SpringApplicationBuilder(CampusMarketApplication.class, MockDependencies.class)
                    .properties("spring.datasource.url=" + url,
                            "spring.datasource.username=" + username,
                            "spring.datasource.password=" + password,
                            "logging.level.root=ERROR")
                    .run("--server.port=0", "--m04.order.enabled=true");
            base = "http://127.0.0.1:" + ((WebServerApplicationContext) context).getWebServer().getPort();
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database target");
            String future = LocalDateTime.now().plusDays(2).withNano(0).toString();
            String body = "{\"itemId\":100,\"appointTime\":\"" + future
                    + "\",\"appointPlace\":\"校园图书馆门口\"}";
            CONVERSATIONS.add(new Conversation(100, 2, 1));
            CONVERSATIONS.add(new Conversation(100, 3, 1));
            Response first = call("POST", "/api/v1/orders", 2L, body, false);
            expect(first, 201, "OK");
            long firstId = first.json.path("data").path("orderId").asLong();
            CREATED.add(firstId);
            check("pending_confirm".equals(first.json.path("data").path("status").asText()), "created state");
            Response second = call("POST", "/api/v1/orders", 3L, body, false);
            expect(second, 201, "OK");
            CREATED.add(second.json.path("data").path("orderId").asLong());
            Response third = call("POST", "/api/v1/orders", 2L, body, false);
            expect(third, 409, "ORDER_DUPLICATE_PENDING");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=100 AND id IN (?,?)",
                    Long.class, CREATED.get(0), CREATED.get(1)) == 2L,
                    "multiple pending requests");
            check("on_sale".equals(jdbc.queryForObject("SELECT status FROM item WHERE id=100", String.class)),
                    "item remains on sale");
            String pastBody = body.replace(future, LocalDateTime.now().minusDays(1).withNano(0).toString());
            expect(call("POST", "/api/v1/orders", 2L, pastBody, false), 400, "INVALID_INPUT");
            expect(call("POST", "/api/v1/orders", null, body, false), 401, "SESSION_EXPIRED");
            expect(call("POST", "/api/v1/orders", 1L, body, false), 403, "SELF_PURCHASE_FORBIDDEN");
            expect(call("POST", "/api/v1/orders", 2L, body, true), 403, "FORBIDDEN");
            expect(call("POST", "/api/v1/orders", 2L, body.replace("100", "999"), false), 404, "ITEM_NOT_FOUND");
            Response buyer = call("GET", "/api/v1/orders?role=buyer&page=1&pageSize=1", 2L, null, false);
            expect(buyer, 200, "OK");
            check(buyer.json.path("data").path("total").asLong() == 1, "buyer total");
            check(buyer.json.path("data").path("items").size() == 1, "buyer page size");
            check(buyer.json.path("data").path("items").get(0).path("buyerId").asLong() == 2,
                    "buyer isolation");
            Response buyerPage2 = call("GET", "/api/v1/orders?role=buyer&page=2&pageSize=1", 2L, null, false);
            check(buyerPage2.json.path("data").path("items").isEmpty(),
                    "stable buyer order");
            Response otherBuyer = call("GET", "/api/v1/orders?role=buyer&page=1&pageSize=10", 3L, null, false);
            check(otherBuyer.json.path("data").path("total").asLong() == 1
                    && otherBuyer.json.path("data").path("items").get(0).path("buyerId").asLong() == 3,
                    "other buyer isolation");
            Response seller = call("GET", "/api/v1/orders?role=seller&page=1&pageSize=10", 1L, null, false);
            check(seller.json.path("data").path("total").asLong() == 2, "seller total");
            expect(call("GET", "/api/v1/orders?role=seller&page=1&pageSize=10", 2L, null, false), 200, "OK");
            expect(call("GET", "/api/v1/orders?role=buyer", null, null, false), 401, "SESSION_EXPIRED");
            expect(call("GET", "/api/v1/orders?role=other", 2L, null, false), 400, "INVALID_INPUT");
            expect(call("GET", "/api/v1/orders?page=0", 2L, null, false), 400, "INVALID_INPUT");
            // Hold the item row lock, submit a request, then commit a seller withdrawal.
            try (Connection lock = DriverManager.getConnection(url, username, password)) {
                lock.setAutoCommit(false);
                try (var statement = lock.prepareStatement("SELECT id FROM item WHERE id=100 FOR UPDATE")) {
                    statement.executeQuery().close();
                }
                CompletableFuture<Response> pending = CompletableFuture.supplyAsync(() -> {
                    try { return call("POST", "/api/v1/orders", 2L, body, false); }
                    catch (Exception exception) { throw new RuntimeException(exception); }
                });
                Thread.sleep(500);
                try (var statement = lock.prepareStatement("UPDATE item SET status='off_shelf' WHERE id=100")) {
                    statement.executeUpdate();
                }
                lock.commit();
                expect(pending.get(), 409, "ORDER_STATE_CONFLICT");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=100", Long.class) == 2L,
                        "withdrawal race creates no order");
            }
            expect(call("POST", "/api/v1/orders", 2L, body, false), 409, "ORDER_STATE_CONFLICT");
            System.out.println("PASS: " + checks + " HTTP/MySQL checks with test-only A/B substitutes");
        } finally {
            if (context != null) {
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                for (Long id : CREATED) {
                    jdbc.update("DELETE FROM trade_order WHERE id=?", id);
                }
                jdbc.update("UPDATE item SET status='on_sale' WHERE id=100 AND status='off_shelf'");
                context.close();
            }
        }
    }

    private static Response call(String method, String path, Long user, String body, boolean disabled) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path));
        if (user != null) builder.header("X-M04-Test-User", user.toString());
        if (disabled) builder.header("X-M04-Test-Disabled", "true");
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), JSON.readTree(response.body()));
    }

    private static void expect(Response response, int status, String code) {
        check(response.status == status && code.equals(response.json.path("code").asText()),
                "HTTP " + status + "/" + code + " (actual " + response.status + "/"
                        + response.json.path("code").asText() + ")");
    }

    private static void check(boolean result, String name) {
        if (!result) throw new AssertionError(name);
        checks++;
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }

    private record Response(int status, JsonNode json) {}

    public static final java.util.concurrent.atomic.AtomicLong FAIL_LOCK_ONCE_ITEM_ID =
            new java.util.concurrent.atomic.AtomicLong(-1);
    public static final Set<Long> ADMIN_RESTORE_BLOCKED_SELLERS = ConcurrentHashMap.newKeySet();
    public static final Set<Long> ADMIN_RESTORE_BLOCKED_ITEMS = ConcurrentHashMap.newKeySet();
    public record Conversation(long itemId, long buyerId, long sellerId) {}
    public static final Set<Conversation> CONVERSATIONS = ConcurrentHashMap.newKeySet();
    public static final java.util.concurrent.ConcurrentMap<String, Long> CONNECTION_IDS =
            new java.util.concurrent.ConcurrentHashMap<>();

    @Configuration(proxyBeanMethods = false)
    public static class MockDependencies {
        @Bean OrderConversationPort orderConversationPort() {
            return (itemId, buyerId, sellerId) -> CONVERSATIONS.contains(new Conversation(itemId, buyerId, sellerId));
        }
        @Bean OrderNoticePort orderNoticePort(JdbcTemplate jdbc) {
            return new OrderNoticePort() {
                @Override public long sendOrderNotice(com.campusmarket.m04order.service.OrderNoticeCommand command) {
                var attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                jdbc.update("INSERT INTO m04_test_order_notice(order_id,item_id,buyer_id,seller_id,recipient_id,event_type) VALUES (?,?,?,?,?,?)",
                        command.orderId(), command.itemId(), command.buyerId(), command.sellerId(),
                        command.recipientId(), command.eventType().name());
                if (attributes != null && "true".equals(
                        attributes.getRequest().getHeader("X-M04-Test-Fail-Notice"))) {
                    throw new IllegalStateException("Injected test notice failure after transactional write");
                }
                return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
                }
                @Override public java.util.List<Long> sendOrderNotices(java.util.List<com.campusmarket.m04order.service.OrderNoticeCommand> commands) {
                    return commands.stream().map(this::sendOrderNotice).toList();
                }
            };
        }

        @Bean OrderIdentityPort orderIdentityPort(JdbcTemplate jdbc) {
            return new OrderIdentityPort() {
                @Override public Long currentUserId() {
                    var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
                    String value = request.getHeader("X-M04-Test-User");
                    return value == null ? null : Long.parseLong(value);
                }
                @Override public void requireActiveAccount(long userId) {
                    var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
                    if ("true".equals(request.getHeader("X-M04-Test-Disabled"))
                            || jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE id=?", Long.class, userId) == 0L) {
                        throw new OrderApplicationService.AccountInactiveException();
                    }
                }
                @Override public void lockAndRequireActiveAccounts(java.util.Collection<Long> ids) {
                    new java.util.TreeSet<>(ids).forEach(this::requireActiveAccount);
                }
                @Override public void lockAccountsAndRequireActive(java.util.Collection<Long> ids, java.util.Collection<Long> required) {
                    new java.util.TreeSet<>(required).forEach(this::requireActiveAccount);
                }
            };
        }
        @Bean OrderItemPort orderItemPort(JdbcTemplate jdbc) {
            return new OrderItemPort() {
                @Override public LockedItem lockById(long itemId) {
                    if (FAIL_LOCK_ONCE_ITEM_ID.compareAndSet(itemId, -1)) {
                        throw new IllegalStateException("Injected one-time item lock failure");
                    }
                    var attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                    String tag = attributes == null ? null
                            : attributes.getRequest().getHeader("X-M04-Test-Connection-Tag");
                    if (tag != null) {
                        CONNECTION_IDS.put(tag, jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                    }
                    boolean invalidSnapshot = attributes != null && "true".equals(attributes.getRequest().getHeader("X-M04-Test-Invalid-Snapshot"));
                    LockedItem locked = jdbc.query("SELECT id, seller_id, status, title, price, cover FROM item WHERE id=? FOR UPDATE",
                            (rs, row) -> new LockedItem(rs.getLong("id"),
                                    rs.getLong("seller_id"), rs.getString("status"), rs.getString("title"), invalidSnapshot ? null : rs.getBigDecimal("price"), rs.getString("cover")), itemId)
                            .stream().findFirst().orElse(null);
                    if (tag != null) try { Thread.sleep(200); }
                    catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
                    return locked;
                }
                @Override public void restoreOnSaleIfSold(long itemId) {
                    if (jdbc.update("UPDATE item SET status='on_sale' WHERE id=? AND status='sold'", itemId) != 1) {
                        throw new OrderApplicationService.OrderConflictException("Item status changed");
                    }
                    var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
                    if ("true".equals(request.getHeader("X-M04-Test-Fail-After-Restore"))) {
                        throw new IllegalStateException("Injected test failure after item restore");
                    }
                }
                @Override public void markSold(long itemId) {
                    if (jdbc.update("UPDATE item SET status='sold' WHERE id=? AND status='on_sale'", itemId) != 1) {
                        throw new OrderApplicationService.OrderConflictException("Item status changed");
                    }
                    var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
                    if ("true".equals(request.getHeader("X-M04-Test-Fail-After-Sell"))) {
                        throw new IllegalStateException("Injected test failure after item update");
                    }
                }
                @Override public AdminCancellationItemDisposition handleAdminCancellation(LockedItem item) {
                    if (!"sold".equals(item.status())) {
                        throw new OrderApplicationService.OrderConflictException("Item is not sold");
                    }
                    if (ADMIN_RESTORE_BLOCKED_SELLERS.contains(item.sellerId())
                            || ADMIN_RESTORE_BLOCKED_ITEMS.contains(item.itemId())) {
                        return AdminCancellationItemDisposition.KEPT_UNAVAILABLE;
                    }
                    if (jdbc.update("UPDATE item SET status='on_sale' WHERE id=? AND seller_id=? AND status='sold'",
                            item.itemId(), item.sellerId()) != 1) {
                        throw new OrderApplicationService.OrderConflictException("Item status changed");
                    }
                    return AdminCancellationItemDisposition.RESTORED_ON_SALE;
                }
            };
        }
    }
}
