import com.campusmarket.CampusMarketApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Isolated HTTP/MySQL snapshot and duplicate checks; creates and removes one reserved item. */
public final class OrderSnapshotCheck {
    private static final long ITEM = 981204;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static String base, body;
    private static int checks;
    private record Response(int status, com.fasterxml.jackson.databind.JsonNode json) {}
    private static Response call(String method, String path, long user, boolean invalid) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base + path)).header("X-M04-Test-User", Long.toString(user));
        if (invalid) request.header("X-M04-Test-Invalid-Snapshot", "true");
        if (method.equals("POST")) request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        else if (method.equals("PUT")) request.PUT(HttpRequest.BodyPublishers.noBody());
        else request.GET();
        var result = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Response(result.statusCode(), JSON.readTree(result.body()));
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
    private static long id(Response r) { return r.json.path("data").path("orderId").asLong(); }
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?")) throw new IllegalArgumentException("wrong DB_URL");
        try (var context = new SpringApplicationBuilder(CampusMarketApplication.class, OrderHttpCheck.MockDependencies.class)
                .properties("spring.datasource.url=" + url, "spring.datasource.username=" + System.getenv("DB_USERNAME"),
                        "spring.datasource.password=" + System.getenv("DB_PASSWORD"), "logging.level.root=ERROR")
                .run("--server.port=0", "--m04.order.enabled=true")) {
            base = "http://127.0.0.1:" + ((WebServerApplicationContext) context).getWebServer().getPort();
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id=?", Long.class, ITEM) == 0, "reserved item available");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "no existing test orders");
            jdbc.update("INSERT INTO item(id,seller_id,status,title,price,cover) VALUES (?,1,'on_sale','原书',12.50,'/old.jpg')", ITEM);
            OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM, 2, 1));
            OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(ITEM, 3, 1));
            body = "{\"itemId\":" + ITEM + ",\"appointTime\":\"" + LocalDateTime.now().plusDays(2).withNano(0) + "\",\"appointPlace\":\"图书馆\",\"itemPriceSnapshot\":0.01}";
            try {
                Response failure = call("POST", "/api/v1/orders", 2, true);
                check(failure.status >= 500, "invalid snapshot fails");
                check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=?", Long.class, ITEM) == 0, "snapshot failure rolled back");
                var a = CompletableFuture.supplyAsync(() -> unchecked());
                var b = CompletableFuture.supplyAsync(() -> unchecked());
                Response x = a.get(), y = b.get();
                check((x.status == 201 && y.status == 409) || (x.status == 409 && y.status == 201), "one of concurrent requests succeeds");
                Response conflict = x.status == 409 ? x : y;
                check("ORDER_DUPLICATE_PENDING".equals(conflict.json.path("code").asText()), "duplicate error code");
                long first = id(x.status == 201 ? x : y);
                check(call("GET", "/api/v1/orders/" + first, 2, false).status == 200, "buyer can view detail");
                check(call("GET", "/api/v1/orders/" + first, 1, false).status == 200, "seller can view detail");
                check(call("GET", "/api/v1/orders/" + first, 3, false).status == 403, "unrelated user forbidden");
                check(call("GET", "/api/v1/orders/999999999", 2, false).status == 404, "missing order");
                Response other = call("POST", "/api/v1/orders", 3, false);
                check(other.status == 201, "different buyer accepted");
                jdbc.update("UPDATE item SET title='新书',price=99.90,cover='/new.jpg' WHERE id=?", ITEM);
                var list = call("GET", "/api/v1/orders?role=buyer&page=1&pageSize=20", 2, false).json.path("data").path("items");
                var snapshot = list.findValues("orderId").stream().anyMatch(n -> n.asLong() == first);
                check(snapshot, "created order appears in list");
                var summary = java.util.stream.StreamSupport.stream(list.spliterator(), false)
                        .filter(n -> n.path("orderId").asLong() == first).findFirst().orElseThrow();
                check("原书".equals(summary.path("itemTitleSnapshot").asText())
                        && summary.path("itemPriceSnapshot").decimalValue().compareTo(new java.math.BigDecimal("12.50")) == 0
                        && "/old.jpg".equals(summary.path("itemCoverSnapshot").asText()), "list returns original snapshots");
                var row = jdbc.queryForMap("SELECT item_title_snapshot,item_price_snapshot,item_cover_snapshot FROM trade_order WHERE id=?", first);
                check("原书".equals(row.get("item_title_snapshot")) && new java.math.BigDecimal("12.50").compareTo((java.math.BigDecimal) row.get("item_price_snapshot")) == 0 && "/old.jpg".equals(row.get("item_cover_snapshot")), "snapshot remains unchanged");
                check(call("PUT", "/api/v1/orders/" + first + "/reject", 1, false).status == 200, "seller rejects");
                Response retry = call("POST", "/api/v1/orders", 2, false);
                check(retry.status == 201, "reapply after rejection");
                check(call("PUT", "/api/v1/orders/" + id(retry) + "/cancel", 2, false).status == 200, "buyer cancels");
                var cancelledDetail = call("GET", "/api/v1/orders/" + id(retry), 2, false).json.path("data");
                check("buyer".equals(cancelledDetail.path("cancelBy").asText())
                        && "买家取消待确认申请".equals(cancelledDetail.path("cancelReason").asText())
                        && !cancelledDetail.path("cancelledAt").isNull(), "buyer cancellation detail fields");
                var cancelledRow = jdbc.queryForMap("SELECT cancel_reason,cancelled_at FROM trade_order WHERE id=?", id(retry));
                check("买家取消待确认申请".equals(cancelledRow.get("cancel_reason"))
                        && cancelledRow.get("cancelled_at") != null, "buyer cancellation persisted in MySQL");
                Response retry2 = call("POST", "/api/v1/orders", 2, false);
                check(retry2.status == 201, "reapply after cancellation");
                check(call("PUT", "/api/v1/orders/" + id(retry2) + "/accept", 1, false).status == 200, "seller accepts");
                check(call("PUT", "/api/v1/orders/" + id(retry2) + "/complete", 1, false).status == 200, "seller confirms");
                var single = call("GET", "/api/v1/orders/" + id(retry2), 2, false).json.path("data");
                check(!single.path("sellerConfirmedAt").isNull() && single.path("buyerConfirmedAt").isNull(), "single confirmation detail");
                check("新书".equals(jdbc.queryForObject("SELECT item_title_snapshot FROM trade_order WHERE id=?", String.class, id(retry2))), "accept preserves created snapshot");
                check("cancelled".equals(jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?", String.class, id(other))), "other buyer auto-cancelled");
                var systemDetail = call("GET", "/api/v1/orders/" + id(other), 3, false).json.path("data");
                check("system".equals(systemDetail.path("cancelBy").asText())
                        && "同商品的其他申请已成交".equals(systemDetail.path("cancelReason").asText())
                        && !systemDetail.path("cancelledAt").isNull(), "detail exposes system cancellation metadata");
                check("原书".equals(jdbc.queryForObject("SELECT item_title_snapshot FROM trade_order WHERE id=?", String.class, first)), "terminal state preserves snapshot");
                System.out.println("PASS: " + checks + " snapshot and duplicate HTTP/MySQL checks");
            } finally {
                OrderHttpCheck.CONVERSATIONS.clear();
                jdbc.update("DELETE FROM trade_order WHERE item_id=?", ITEM);
                jdbc.update("DELETE FROM item WHERE id=?", ITEM);
            }
        }
    }
    private static Response unchecked() { try { return call("POST", "/api/v1/orders", 2, false); } catch (Exception e) { throw new CompletionException(e); } }
}
