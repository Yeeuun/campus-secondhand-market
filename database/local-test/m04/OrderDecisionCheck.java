import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test-only A/B adapters are supplied by OrderHttpCheck.MockDependencies. */
public final class OrderDecisionCheck {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Long> CREATED = new ArrayList<>();
    private static String base;
    private static int checks;

    public static void main(String[] args) throws Exception {
        String url = required("DB_URL");
        if (!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev"))
            throw new IllegalArgumentException("Only the isolated M04 test database is allowed");
        ConfigurableApplicationContext context = null;
        try {
            context = new SpringApplicationBuilder(CampusMarketApplication.class,
                    OrderHttpCheck.MockDependencies.class)
                    .properties("spring.datasource.url=" + url,
                            "spring.datasource.username=" + required("DB_USERNAME"),
                            "spring.datasource.password=" + required("DB_PASSWORD"))
                    .run("--server.port=0", "--m04.order.enabled=true");
            base = "http://127.0.0.1:" + ((WebServerApplicationContext) context).getWebServer().getPort();
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            TradeOrderRepository repository = context.getBean(TradeOrderRepository.class);
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order", Long.class) == 0L,
                    "test database must start with no orders");
            String future = LocalDateTime.now().plusDays(2).withNano(0).toString();
            long rejected = create(2, future);
            long accepted = create(3, future);
            expect(call("PUT", rejected, "reject", 2, false), 403, "FORBIDDEN");
            expect(call("PUT", rejected, "reject", 1, false), 200, "OK");
            check(noticeCount(jdbc,rejected,"ORDER_REJECTED",2)==1,"reject notice goes to buyer");
            long autoCancelled = create(2, future);
            check(status(jdbc, rejected).equals("rejected"), "rejected state");
            check(status(jdbc, accepted).equals("pending_confirm"), "reject leaves other request");
            check(itemStatus(jdbc).equals("on_sale"), "reject leaves item on sale");
            expect(call("PUT", accepted, "accept", 2, false), 403, "FORBIDDEN");
            expect(call("PUT", accepted, "accept", 1, false), 200, "OK");
            check(status(jdbc, accepted).equals("pending_trade"), "accepted state");
            check(repository.findById(accepted).orElseThrow().getAgreedAt() != null, "agreed_at stored");
            check(itemStatus(jdbc).equals("sold"), "B mock marks item sold");
            check(status(jdbc, autoCancelled).equals("cancelled")
                    && "system".equals(jdbc.queryForObject("SELECT cancel_by FROM trade_order WHERE id=?",
                    String.class, autoCancelled)), "other pending request cancelled by system");
            check(noticeCount(jdbc,accepted,"ORDER_ACCEPTED",3)==1
                    && noticeCount(jdbc,autoCancelled,"OTHER_REQUEST_CLOSED",2)==1,
                    "accepted and system-closed buyer notices");
            check(status(jdbc, rejected).equals("rejected"), "rejected request unchanged");
            expect(call("PUT", accepted, "accept", 1, false), 409, "ORDER_STATE_CONFLICT");
            expect(call("PUT", autoCancelled, "accept", 1, false), 409, "ORDER_STATE_CONFLICT");
            jdbc.update("UPDATE item SET status='on_sale' WHERE id=100");
            long expired = directPending(repository, LocalDateTime.now().minusMinutes(1));
            expect(call("PUT", expired, "accept", 1, false), 409, "ORDER_STATE_CONFLICT");
            check(status(jdbc, expired).equals("pending_confirm") && itemStatus(jdbc).equals("on_sale"),
                    "expired appointment changes nothing");
            expect(call("PUT", expired, "reject", 1, false), 200, "OK");
            long candidateA = create(2, future);
            long candidateB = create(3, future);
            CompletableFuture<Response> a = CompletableFuture.supplyAsync(() -> uncheckedCall(candidateA, "a"));
            CompletableFuture<Response> b = CompletableFuture.supplyAsync(() -> uncheckedCall(candidateB, "b"));
            Response ar = a.get(), br = b.get();
            check(OrderHttpCheck.CONNECTION_IDS.get("a") != null
                    && OrderHttpCheck.CONNECTION_IDS.get("b") != null
                    && !OrderHttpCheck.CONNECTION_IDS.get("a").equals(OrderHttpCheck.CONNECTION_IDS.get("b")),
                    "concurrent requests used separate MySQL connections");
            check((ar.status == 200 && br.status == 409) || (ar.status == 409 && br.status == 200),
                    "concurrent accept has one winner");
            check((status(jdbc, candidateA).equals("pending_trade") && status(jdbc, candidateB).equals("cancelled"))
                    || (status(jdbc, candidateB).equals("pending_trade") && status(jdbc, candidateA).equals("cancelled")),
                    "concurrent order states");
            check(itemStatus(jdbc).equals("sold"), "concurrent item state");
            long winning= status(jdbc,candidateA).equals("pending_trade") ? candidateA : candidateB;
            long losing= winning==candidateA ? candidateB : candidateA;
            long winningBuyer= winning==candidateA ? 2 : 3;
            long losingBuyer= losing==candidateA ? 2 : 3;
            check(noticeCount(jdbc,winning,"ORDER_ACCEPTED",winningBuyer)==1
                    && noticeCount(jdbc,losing,"OTHER_REQUEST_CLOSED",losingBuyer)==1,
                    "concurrent acceptance notifies only effective transitions");
            jdbc.update("UPDATE item SET status='on_sale' WHERE id=100");
            long rollbackA = create(2, future);
            long rollbackB = create(3, future);
            expect(call("PUT", rollbackA, "accept", 1, true), 500, "INTERNAL_ERROR");
            check(status(jdbc, rollbackA).equals("pending_confirm")
                    && status(jdbc, rollbackB).equals("pending_confirm")
                    && itemStatus(jdbc).equals("on_sale"), "transaction rollback after item update");
            System.out.println("PASS: " + checks + " accept/reject HTTP/MySQL checks");
        } finally {
            if (context != null) {
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                for (Long id : CREATED) jdbc.update("DELETE FROM trade_order WHERE id=?", id);
                jdbc.update("UPDATE item SET status='on_sale' WHERE id=100 AND status <> 'on_sale'");
                context.close();
            }
        }
    }

    private static long create(long buyer, String appointment) throws Exception {
        OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(100, buyer, 1));
        String body = "{\"itemId\":100,\"appointTime\":\"" + appointment
                + "\",\"appointPlace\":\"图书馆门口\"}";
        Response response = request("POST", "/api/v1/orders", buyer, body, false);
        expect(response, 201, "OK");
        long id = response.json.path("data").path("orderId").asLong();
        CREATED.add(id);
        return id;
    }

    private static long directPending(TradeOrderRepository repository, LocalDateTime appointment) {
        TradeOrder order = new TradeOrder();
        order.setItemTitleSnapshot("测试商品"); order.setItemPriceSnapshot(new java.math.BigDecimal("12.50")); order.setItemCoverSnapshot("/uploads/test.jpg");
        order.setItemId(100L); order.setBuyerId(2L); order.setSellerId(1L);
        order.setStatus(OrderStatus.PENDING_CONFIRM); order.setAppointTime(appointment);
        order.setAppointPlace("图书馆门口");
        long id = repository.insert(order); CREATED.add(id); return id;
    }

    private static Response uncheckedCall(long id, String tag) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/v1/orders/" + id + "/accept"))
                    .header("X-M04-Test-User", "1")
                    .header("X-M04-Test-Connection-Tag", tag)
                    .PUT(HttpRequest.BodyPublishers.noBody()).build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), JSON.readTree(response.body()));
        }
        catch (Exception exception) { throw new RuntimeException(exception); }
    }

    private static Response call(String method, long id, String action, long user, boolean fail) throws Exception {
        return request(method, "/api/v1/orders/" + id + "/" + action, user, null, fail);
    }

    private static Response request(String method, String path, long user, String body, boolean fail) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path))
                .header("X-M04-Test-User", Long.toString(user));
        if (fail) builder.header("X-M04-Test-Fail-After-Sell", "true");
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), JSON.readTree(response.body()));
    }

    private static void expect(Response response, int status, String code) {
        check(response.status == status && code.equals(response.json.path("code").asText()),
                "expected " + status + "/" + code + " got " + response.status + "/"
                + response.json.path("code").asText());
    }

    private static String status(JdbcTemplate jdbc, long id) {
        return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?", String.class, id);
    }
    private static String itemStatus(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT status FROM item WHERE id=100", String.class);
    }
    private static long noticeCount(JdbcTemplate jdbc,long order,String event,long recipient) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=? AND recipient_id=?",
                Long.class,order,event,recipient);
    }
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name); checks++;
    }
    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
    private record Response(int status, JsonNode json) {}
}
