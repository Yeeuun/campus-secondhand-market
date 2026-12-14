import com.campusmarket.CampusMarketApplication;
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

/** Isolated HTTP/MySQL lifecycle check with test-only A/B adapters. */
public final class OrderLifecycleCheck {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Long> ORDERS = new ArrayList<>();
    private static final List<Long> ITEMS = new ArrayList<>();
    private static String base;
    private static int checks;
    private static String future;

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
            check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id BETWEEN 101 AND 107", Long.class) == 0L,
                    "test item IDs must be free");
            for (long item=101; item<=107; item++) {
                jdbc.update("INSERT INTO item(id,seller_id,status) VALUES (?,1,'on_sale')", item);
                ITEMS.add(item);
            }
            future = LocalDateTime.now().plusDays(2).withNano(0).toString();

            long pendingBuyer = create(101, 2), pendingOther = create(101, 3);
            check(noticeCount(jdbc, pendingBuyer, "ORDER_CREATED", 1) == 1,
                    "created notice goes to seller once");
            expect(act(pendingBuyer, "cancel", 3, false), 403, "FORBIDDEN");
            expect(act(pendingBuyer, "cancel", 2, false), 200, "OK");
            check(noticeCount(jdbc, pendingBuyer, "BUYER_CANCELLED", 1) == 1,
                    "buyer cancellation notice goes to seller");
            check(state(jdbc,pendingBuyer).equals("cancelled") && source(jdbc,pendingBuyer).equals("buyer"),
                    "buyer cancels pending request");
            TradeOrder buyerCancelled = repository.findById(pendingBuyer).orElseThrow();
            check("买家取消待确认申请".equals(buyerCancelled.getCancelReason())
                    && buyerCancelled.getCancelledAt() != null, "buyer cancel reason and business time persisted");
            check(state(jdbc,pendingOther).equals("pending_confirm") && itemState(jdbc,101).equals("on_sale"),
                    "pending cancellation leaves other request and item");
            expect(act(pendingOther, "cancel", 1, false), 200, "OK");
            check(noticeCount(jdbc, pendingOther, "SELLER_CANCELLED", 3) == 1,
                    "seller cancellation notice goes to buyer");
            TradeOrder sellerCancelled = repository.findById(pendingOther).orElseThrow();
            check(source(jdbc,pendingOther).equals("seller")
                    && "卖家取消待确认申请".equals(sellerCancelled.getCancelReason())
                    && sellerCancelled.getCancelledAt() != null, "seller cancellation metadata");
            expect(act(pendingBuyer, "cancel", 2, false), 409, "ORDER_STATE_CONFLICT");
            check(repository.findById(pendingBuyer).orElseThrow().getCancelledAt()
                    .equals(buyerCancelled.getCancelledAt()), "repeated cancellation preserves first time");

            long trade = create(102, 2), systemClosed = create(102, 3);
            expect(act(trade, "accept", 1, false), 200, "OK");
            TradeOrder systemCancelled = repository.findById(systemClosed).orElseThrow();
            check(noticeCount(jdbc, trade, "ORDER_ACCEPTED", 2) == 1
                    && noticeCount(jdbc, systemClosed, "OTHER_REQUEST_CLOSED", 3) == 1,
                    "accept and actual other-order closure notices");
            check(state(jdbc,systemClosed).equals("cancelled") && source(jdbc,systemClosed).equals("system")
                    && "同商品的其他申请已成交".equals(systemCancelled.getCancelReason())
                    && systemCancelled.getCancelledAt() != null, "accepted trade closes other request with reason/time");
            expect(act(trade, "cancel", 2, false), 200, "OK");
            TradeOrder tradeCancelled = repository.findById(trade).orElseThrow();
            check(itemState(jdbc,102).equals("on_sale") && state(jdbc,trade).equals("cancelled")
                    && source(jdbc,trade).equals("buyer")
                    && "买家取消线下交易".equals(tradeCancelled.getCancelReason())
                    && tradeCancelled.getCancelledAt() != null, "trade cancellation restores item and persists metadata");
            check(state(jdbc,systemClosed).equals("cancelled"), "system-closed request remains closed");

            long offShelf = create(103, 3);
            expect(act(offShelf, "accept", 1, false), 200, "OK");
            jdbc.update("UPDATE item SET status='off_shelf' WHERE id=103");
            expect(act(offShelf, "cancel", 1, false), 200, "OK");
            TradeOrder offShelfCancelled = repository.findById(offShelf).orElseThrow();
            check(itemState(jdbc,103).equals("off_shelf") && source(jdbc,offShelf).equals("seller")
                    && "卖家取消线下交易".equals(offShelfCancelled.getCancelReason())
                    && offShelfCancelled.getCancelledAt() != null, "seller cancel preserves withdrawal and metadata");

            long confirm = create(104, 2);
            expect(act(confirm, "accept", 1, false), 200, "OK");
            expect(act(confirm, "complete", 3, false), 403, "FORBIDDEN");
            expect(act(confirm, "complete", 2, false), 200, "OK");
            check(noticeCount(jdbc, confirm, "ORDER_PARTY_CONFIRMED", 1) == 1,
                    "first confirmation notifies only other party");
            TradeOrder firstConfirmation = repository.findById(confirm).orElseThrow();
            check(firstConfirmation.getStatus().getValue().equals("pending_trade")
                    && firstConfirmation.getBuyerConfirmedAt() != null
                    && firstConfirmation.getSellerConfirmedAt() == null, "one confirmation keeps pending trade");
            expect(act(confirm, "complete", 2, false), 200, "OK");
            check(repository.findById(confirm).orElseThrow().getBuyerConfirmedAt()
                    .equals(firstConfirmation.getBuyerConfirmedAt()), "repeat buyer confirmation keeps first time");
            check(noticeCount(jdbc, confirm, "ORDER_PARTY_CONFIRMED", 1) == 1,
                    "repeat confirmation emits no notice");
            expect(act(confirm, "complete", 1, false), 200, "OK");
            check(noticeCount(jdbc, confirm, "ORDER_COMPLETED", 1) == 1
                    && noticeCount(jdbc, confirm, "ORDER_COMPLETED", 2) == 1
                    && noticeCount(jdbc, confirm, "ORDER_PARTY_CONFIRMED", 2) == 0,
                    "second confirmation emits completed notices only");
            TradeOrder completed = repository.findById(confirm).orElseThrow();
            check(completed.getStatus().getValue().equals("completed")
                    && completed.getSellerConfirmedAt() != null && completed.getCompletedAt() != null,
                    "both confirmations complete order");
            check(completed.getCancelBy() == null && completed.getCancelReason() == null
                    && completed.getCancelledAt() == null, "completed order has no cancellation fields");
            expect(act(confirm, "complete", 1, false), 200, "OK");
            TradeOrder repeated = repository.findById(confirm).orElseThrow();
            check(repeated.getSellerConfirmedAt().equals(completed.getSellerConfirmedAt())
                    && repeated.getCompletedAt().equals(completed.getCompletedAt()),
                    "repeat completion keeps first timestamps");
            expect(act(confirm, "cancel", 2, false), 409, "ORDER_STATE_CONFLICT");

            long simultaneous = create(105, 2);
            expect(act(simultaneous, "accept", 1, false), 200, "OK");
            CompletableFuture<Response> buyer = CompletableFuture.supplyAsync(() -> uncheckedAct(simultaneous,"complete",2));
            CompletableFuture<Response> seller = CompletableFuture.supplyAsync(() -> uncheckedAct(simultaneous,"complete",1));
            expect(buyer.get(), 200, "OK"); expect(seller.get(), 200, "OK");
            TradeOrder simultaneousResult = repository.findById(simultaneous).orElseThrow();
            check(simultaneousResult.getStatus().getValue().equals("completed")
                    && simultaneousResult.getBuyerConfirmedAt() != null
                    && simultaneousResult.getSellerConfirmedAt() != null
                    && simultaneousResult.getCompletedAt() != null,
                    "parallel confirmations complete once");
            check(noticeCount(jdbc, simultaneous, "ORDER_COMPLETED", 1) == 1
                    && noticeCount(jdbc, simultaneous, "ORDER_COMPLETED", 2) == 1
                    && noticeTotal(jdbc, simultaneous, "ORDER_PARTY_CONFIRMED") == 1,
                    "parallel completion emits one first-confirmation and two completion notices");

            long racing = create(106, 2);
            expect(act(racing, "accept", 1, false), 200, "OK");
            expect(act(racing, "complete", 2, false), 200, "OK");
            CompletableFuture<Response> cancel = CompletableFuture.supplyAsync(() -> uncheckedAct(racing,"cancel",2));
            CompletableFuture<Response> finish = CompletableFuture.supplyAsync(() -> uncheckedAct(racing,"complete",1));
            Response cr = cancel.get(), fr = finish.get();
            check((cr.status == 200 && fr.status == 409) || (cr.status == 409 && fr.status == 200),
                    "cancel versus final completion has one winner");
            TradeOrder raceResult = repository.findById(racing).orElseThrow();
            check((raceResult.getStatus().getValue().equals("cancelled") && itemState(jdbc,106).equals("on_sale"))
                    || (raceResult.getStatus().getValue().equals("completed") && itemState(jdbc,106).equals("sold")),
                    "race leaves consistent item and order");

            long rollback = create(107, 2);
            expect(act(rollback, "accept", 1, false), 200, "OK");
            expect(act(rollback, "cancel", 2, true), 500, "INTERNAL_ERROR");
            check(state(jdbc,rollback).equals("pending_trade") && itemState(jdbc,107).equals("sold")
                    && source(jdbc,rollback) == null
                    && repository.findById(rollback).orElseThrow().getCancelReason() == null
                    && repository.findById(rollback).orElseThrow().getCancelledAt() == null,
                    "item restoration failure rolls back order and item");
            HttpResponse<String> noticeFailure = requestNoticeFailure(rollback, 2);
            expect(new Response(noticeFailure.statusCode(), JSON.readTree(noticeFailure.body())), 500, "INTERNAL_ERROR");
            check(state(jdbc, rollback).equals("pending_trade") && itemState(jdbc, 107).equals("sold")
                    && noticeTotal(jdbc, rollback, "BUYER_CANCELLED") == 0,
                    "notice write failure rolls back notice, order and item restore");
            System.out.println("PASS: " + checks + " cancel/complete HTTP/MySQL checks");
        } finally {
            if (context != null) {
                JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
                for (Long id:ORDERS) jdbc.update("DELETE FROM trade_order WHERE id=?",id);
                for (Long id:ITEMS) jdbc.update("DELETE FROM item WHERE id=?",id);
                context.close();
            }
        }
    }

    private static long create(long item, long buyer) throws Exception {
        OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(item, buyer, 1));
        String body="{\"itemId\":"+item+",\"appointTime\":\""+future
                +"\",\"appointPlace\":\"图书馆门口\"}";
        Response response=request("POST","/api/v1/orders",buyer,body,false);
        expect(response,201,"OK");
        long id=response.json.path("data").path("orderId").asLong();
        ORDERS.add(id); return id;
    }
    private static Response act(long id,String action,long user,boolean fail) throws Exception {
        return request("PUT","/api/v1/orders/"+id+"/"+action,user,null,fail);
    }
    private static Response uncheckedAct(long id,String action,long user) {
        try { return act(id,action,user,false); }
        catch(Exception exception) { throw new RuntimeException(exception); }
    }
    private static Response request(String method,String path,long user,String body,boolean fail) throws Exception {
        HttpRequest.Builder builder=HttpRequest.newBuilder(URI.create(base+path))
                .header("X-M04-Test-User",Long.toString(user));
        if(fail) builder.header("X-M04-Test-Fail-After-Restore","true");
        if(body!=null) builder.header("Content-Type","application/json");
        builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response=HTTP.send(builder.build(),HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(),JSON.readTree(response.body()));
    }
    private static HttpResponse<String> requestNoticeFailure(long id,long user) throws Exception {
        HttpRequest request=HttpRequest.newBuilder(URI.create(base+"/api/v1/orders/"+id+"/cancel"))
                .header("X-M04-Test-User",Long.toString(user))
                .header("X-M04-Test-Fail-Notice","true")
                .PUT(HttpRequest.BodyPublishers.noBody()).build();
        return HTTP.send(request,HttpResponse.BodyHandlers.ofString());
    }
    private static void expect(Response response,int status,String code) {
        check(response.status==status && code.equals(response.json.path("code").asText()),
                "expected "+status+"/"+code+" got "+response.status+"/"+response.json.path("code").asText());
    }
    private static String state(JdbcTemplate jdbc,long id) {
        return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,id);
    }
    private static String source(JdbcTemplate jdbc,long id) {
        return jdbc.queryForObject("SELECT cancel_by FROM trade_order WHERE id=?",String.class,id);
    }
    private static String itemState(JdbcTemplate jdbc,long id) {
        return jdbc.queryForObject("SELECT status FROM item WHERE id=?",String.class,id);
    }
    private static long noticeCount(JdbcTemplate jdbc,long order,String event,long recipient) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=? AND recipient_id=?",
                Long.class,order,event,recipient);
    }
    private static long noticeTotal(JdbcTemplate jdbc,long order,String event) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=?",
                Long.class,order,event);
    }
    private static void check(boolean condition,String name) {
        if(!condition) throw new AssertionError(name); checks++;
    }
    private static String required(String name) {
        String value=System.getenv(name);
        if(value==null || value.isBlank()) throw new IllegalArgumentException(name+" is required");
        return value;
    }
    private record Response(int status,JsonNode json) {}
}
