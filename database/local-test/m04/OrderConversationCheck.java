import com.campusmarket.CampusMarketApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Isolated HTTP/MySQL creation checks; fake conversations contain no messages. */
public class OrderConversationCheck {
    private static final long ITEM = 981205;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static String base;
    private static int checks;
    private record Response(int status, JsonNode body) {}
    private static Response create(long buyer, LocalDateTime time, boolean failNotice) throws Exception {
        String body = "{\"itemId\":" + ITEM + ",\"appointTime\":\"" + time.withNano(0)
                + "\",\"appointPlace\":\"library\"}";
        var request = HttpRequest.newBuilder(URI.create(base + "/api/v1/orders"))
                .header("X-M04-Test-User", Long.toString(buyer)).header("Content-Type", "application/json");
        if (failNotice) request.header("X-M04-Test-Fail-Notice", "true");
        var response = HTTP.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), JSON.readTree(response.body()));
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
    private static void missing(Response response) {
        check(response.status == 409 && "ORDER_CONVERSATION_REQUIRED".equals(response.body.path("code").asText()), "conversation required");
        check("请先点击咨询卖家，沟通约定时间地点后再下单。".equals(response.body.path("message").asText()), "message");
    }
    public static void main(String[] args) throws Exception {
        var factory = new org.springframework.beans.factory.support.DefaultListableBeanFactory();
        factory.registerSingleton("identity", new com.campusmarket.m04order.service.OrderIdentityPort() {
            public Long currentUserId() { return 2L; }
            public void requireActiveAccount(long id) {}
            public void lockAndRequireActiveAccounts(java.util.Collection<Long> ids) { ids.forEach(this::requireActiveAccount); }
            public void lockAccountsAndRequireActive(java.util.Collection<Long> ids, java.util.Collection<Long> required) { required.forEach(this::requireActiveAccount); }
        });
        var itemPort = new com.campusmarket.m04order.service.OrderItemPort() {
            public LockedItem lockById(long id) { return null; }
            public void markSold(long id) {}
            public void restoreOnSaleIfSold(long id) {}
        };
        var repository = new com.campusmarket.m04order.repository.TradeOrderRepository(null);
        factory.registerSingleton("items", itemPort);
        factory.registerSingleton("orders", repository);
        factory.registerSingleton("locking", new com.campusmarket.m04order.service.OrderLockingService(repository, itemPort));
        factory.registerSingleton("notice", new com.campusmarket.m04order.service.OrderNoticePort() {
            public long sendOrderNotice(com.campusmarket.m04order.service.OrderNoticeCommand command) { return 1L; }
            public java.util.List<Long> sendOrderNotices(java.util.List<com.campusmarket.m04order.service.OrderNoticeCommand> commands) { return commands.stream().map(this::sendOrderNotice).toList(); }
        });
        try {
            factory.createBean(com.campusmarket.m04order.service.OrderApplicationService.class,
                    org.springframework.beans.factory.config.AutowireCapableBeanFactory.AUTOWIRE_CONSTRUCTOR, false);
            throw new AssertionError("missing conversation port accepted");
        } catch (org.springframework.beans.factory.UnsatisfiedDependencyException expected) {
            check(expected.getMessage().contains("OrderConversationPort"), "missing port fails closed");
        }
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?")) throw new IllegalArgumentException("wrong DB_URL");
        try (var context = new SpringApplicationBuilder(CampusMarketApplication.class, OrderHttpCheck.MockDependencies.class)
                .properties("spring.datasource.url=" + url, "spring.datasource.username=" + System.getenv("DB_USERNAME"),
                        "spring.datasource.password=" + System.getenv("DB_PASSWORD"), "logging.level.root=ERROR")
                .run("--server.port=0", "--m04.order.enabled=true", "--m04.order.auto-complete.initial-delay-ms=3600000")) {
            base = "http://127.0.0.1:" + ((WebServerApplicationContext) context).getWebServer().getPort();
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id=?", Long.class, ITEM) == 0, "item free");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "orders free");
            jdbc.update("INSERT INTO item(id,seller_id,status,title,price,cover) VALUES (?,1,'on_sale','test',12.50,'/test.jpg')", ITEM);
            try {
                var future = LocalDateTime.now().plusDays(2);
                OrderHttpCheck.CONVERSATIONS.clear();
                missing(create(2, future, false));
                OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM + 1, 2, 1));
                missing(create(2, future, false));
                OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM, 3, 1));
                missing(create(2, future, false));
                OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM, 2, 3));
                missing(create(2, future, false));
                check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "no orders after rejection");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE item_id=?", Long.class, ITEM) == 0, "no notices after rejection");
                OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM, 2, 1));
                check(create(2, future, true).status >= 500, "notice failure");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "notice failure rolls back order");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE item_id=?", Long.class, ITEM) == 0, "notice failure rolls back notice");
                var success = create(2, future, false);
                check(success.status == 201, "matching conversation without messages accepted");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE item_id=? AND event_type='ORDER_CREATED'", Long.class, ITEM) == 1, "created notice");
                var duplicate = create(2, future, false);
                check(duplicate.status == 409 && "ORDER_DUPLICATE_PENDING".equals(duplicate.body.path("code").asText()), "duplicate");
                check(create(3, LocalDateTime.now().minusDays(1), false).status == 400, "past appointment");
                for (String state : new String[]{"sold", "off_shelf"}) {
                    jdbc.update("UPDATE item SET status=? WHERE id=?", state, ITEM);
                    var response = create(3, future, false);
                    check(response.status == 409 && "ORDER_STATE_CONFLICT".equals(response.body.path("code").asText()), state);
                }
                System.out.println("OrderConversationCheck: " + checks + " checks passed");
            } finally {
                OrderHttpCheck.CONVERSATIONS.clear();
                jdbc.update("DELETE FROM trade_order WHERE item_id=?", ITEM);
                jdbc.update("DELETE FROM item WHERE id=?", ITEM);
                check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "orders cleaned");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id=?", Long.class, ITEM) == 0, "item cleaned");
            }
        }
    }
}
