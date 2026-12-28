import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderAutoCompletionScheduler;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** M04-only fixed-time direct scan plus real scheduler/restart check. */
public final class OrderAutoCompletionCheck {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Long> ORDER_IDS = new ArrayList<>();
    private static final List<Long> ITEM_IDS = new ArrayList<>();
    private static final LocalDateTime NOW = LocalDateTime.of(2026,12,13,12,0);
    private static int checks;
    private static String base;

    public static void main(String[] args) throws Exception {
        String url=required("DB_URL"), user=required("DB_USERNAME"), password=required("DB_PASSWORD");
        if(!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev"))
            throw new IllegalArgumentException("Only the isolated M04 database is allowed");
        ConfigurableApplicationContext context=null;
        try {
            context=start(url,user,password,3600000);
            base="http://127.0.0.1:"+((WebServerApplicationContext)context).getWebServer().getPort();
            JdbcTemplate jdbc=context.getBean(JdbcTemplate.class);
            TradeOrderRepository repository=context.getBean(TradeOrderRepository.class);
            OrderAutoCompletionScheduler scheduler=context.getBean(OrderAutoCompletionScheduler.class);
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order",Long.class)==0L,"test orders empty");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id BETWEEN 201 AND 213",Long.class)==0L,"test item IDs free");
            for(long item=201;item<=213;item++) {
                jdbc.update("INSERT INTO item(id,seller_id,status) VALUES (?,1,'sold')",item);
                ITEM_IDS.add(item);
            }
            LocalDateTime cutoff=NOW.minusHours(72);
            long notDue=insert(repository,201,OrderStatus.PENDING_TRADE,cutoff.plusSeconds(1),null,null,null);
            long exact=insert(repository,202,OrderStatus.PENDING_TRADE,cutoff,null,null,null);
            LocalDateTime firstBuyer=NOW.minusHours(1);
            long past=insert(repository,203,OrderStatus.PENDING_TRADE,cutoff.minusSeconds(1),firstBuyer,null,null);
            long completed=insert(repository,204,OrderStatus.COMPLETED,cutoff.minusHours(2),null,null,NOW.minusDays(1));
            long cancelled=insert(repository,205,OrderStatus.CANCELLED,cutoff.minusHours(3),null,null,null);
            long rejected=insert(repository,206,OrderStatus.REJECTED,cutoff.minusHours(4),null,null,null);
            long pending=insert(repository,207,OrderStatus.PENDING_CONFIRM,cutoff.minusHours(5),null,null,null);
            long retry=insert(repository,208,OrderStatus.PENDING_TRADE,cutoff.minusHours(6),null,null,null);
            long later=insert(repository,209,OrderStatus.PENDING_TRADE,cutoff.minusHours(7),null,null,null);
            OrderHttpCheck.FAIL_LOCK_ONCE_ITEM_ID.set(209);
            var first=scheduler.runOnce(NOW);
            check(first.scanned()==4 && first.completed()==3 && first.failed()==1,
                    "batch size 2 advances past failed earliest order");
            check(autoNoticeCount(jdbc,exact)==2 && autoNoticeCount(jdbc,past)==2
                    && autoNoticeCount(jdbc,retry)==2,
                    "only successfully auto-completed orders notify both parties");
            check(status(jdbc,later).equals("pending_trade") && status(jdbc,retry).equals("completed")
                    && status(jdbc,exact).equals("completed") && status(jdbc,past).equals("completed"),
                    "due states after first scan");
            check(repository.findById(exact).orElseThrow().getCompletedAt().equals(NOW),"exact 72h completion time");
            TradeOrder pastAfter=repository.findById(past).orElseThrow();
            check(pastAfter.getBuyerConfirmedAt().equals(firstBuyer) && pastAfter.getSellerConfirmedAt()==null,
                    "existing confirmation retained and missing confirmation not forged");
            check(status(jdbc,notDue).equals("pending_trade") && status(jdbc,completed).equals("completed")
                    && status(jdbc,cancelled).equals("cancelled") && status(jdbc,rejected).equals("rejected")
                    && status(jdbc,pending).equals("pending_confirm"),"non-due and other states untouched");
            LocalDateTime originalCompleted=repository.findById(exact).orElseThrow().getCompletedAt();
            var second=scheduler.runOnce(NOW);
            check(second.scanned()==1 && second.completed()==1 && second.failed()==0,
                    "failed order retried next scan");
            check(status(jdbc,later).equals("completed"),"retry completed");
            check(autoNoticeCount(jdbc,later)==2,"retried due order emits one pair");
            var repeat=scheduler.runOnce(NOW);
            check(repeat.scanned()==0 && repeat.completed()==0
                    && repository.findById(exact).orElseThrow().getCompletedAt().equals(originalCompleted),
                    "repeat scan does not overwrite completed time");
            check(autoNoticeCount(jdbc,exact)==2 && autoNoticeCount(jdbc,later)==2,
                    "repeat scan emits no duplicate completion notices");
            var laterScan=scheduler.runOnce(NOW.plusSeconds(1));
            check(laterScan.scanned()==1 && laterScan.completed()==1
                    && status(jdbc,notDue).equals("completed"),
                    "newly due order is picked up when time advances");
            check(autoNoticeCount(jdbc,notDue)==2,"newly due order notifies both parties");

            long manual=insert(repository,210,OrderStatus.PENDING_TRADE,cutoff.minusHours(8),NOW.minusHours(2),null,null);
            CompletableFuture<org.springframework.http.HttpStatusCode> auto=CompletableFuture.supplyAsync(() -> {
                scheduler.runOnce(NOW); return org.springframework.http.HttpStatus.OK;
            });
            CompletableFuture<Integer> confirm=CompletableFuture.supplyAsync(() -> http(manual,"complete",1));
            auto.get(); int confirmationStatus=confirm.get();
            check(confirmationStatus==200 || confirmationStatus==409,"auto versus manual response");
            TradeOrder manualResult=repository.findById(manual).orElseThrow();
            check(manualResult.getStatus()==OrderStatus.COMPLETED && manualResult.getCompletedAt()!=null
                    && manualResult.getBuyerConfirmedAt()!=null,"auto versus manual final state");
            check(completionNoticeTotal(jdbc,manual)==2,
                    "auto/manual race emits exactly one completion pair");

            long race=insert(repository,211,OrderStatus.PENDING_TRADE,cutoff.minusHours(9),null,null,null);
            CompletableFuture<Integer> autoRace=CompletableFuture.supplyAsync(() -> {
                scheduler.runOnce(NOW); return 1;
            });
            CompletableFuture<Integer> cancelRace=CompletableFuture.supplyAsync(() -> http(race,"cancel",2));
            autoRace.get(); int cancelCode=cancelRace.get();
            TradeOrder raceResult=repository.findById(race).orElseThrow();
            check(cancelCode==200 || cancelCode==409,"auto versus cancel response");
            check((raceResult.getStatus()==OrderStatus.CANCELLED && itemStatus(jdbc,211).equals("on_sale"))
                    || (raceResult.getStatus()==OrderStatus.COMPLETED && itemStatus(jdbc,211).equals("sold")),
                    "auto versus cancel consistent state");
            check((raceResult.getStatus()==OrderStatus.CANCELLED
                    && noticeTotal(jdbc,race,"BUYER_CANCELLED")==1 && completionNoticeTotal(jdbc,race)==0)
                    || (raceResult.getStatus()==OrderStatus.COMPLETED
                    && noticeTotal(jdbc,race,"BUYER_CANCELLED")==0 && autoNoticeCount(jdbc,race)==2),
                    "auto versus cancel notifies only the winning transition");

            // Restart with an outstanding due record. A real @Scheduled invocation must catch it up.
            long restart=insert(repository,213,OrderStatus.PENDING_TRADE,cutoff.minusHours(10),null,null,null);
            context.close(); context=null;
            context=start(url,user,password,100);
            JdbcTemplate restartedJdbc=context.getBean(JdbcTemplate.class);
            long deadline=System.currentTimeMillis()+6000;
            while(System.currentTimeMillis()<deadline && status(restartedJdbc,restart).equals("pending_trade"))
                Thread.sleep(100);
            check(status(restartedJdbc,restart).equals("completed"),"real scheduler restart catch-up");
            check(autoNoticeCount(restartedJdbc,restart)==2,"scheduler restart emits one pair");
            System.out.println("PASS: "+checks+" direct-scan and real-scheduler MySQL checks");
        } finally {
            if(context!=null) context.close();
            try(var connection=DriverManager.getConnection(url,user,password)) {
                for(Long id:ORDER_IDS) try(var statement=connection.prepareStatement("DELETE FROM trade_order WHERE id=?")) {
                    statement.setLong(1,id); statement.executeUpdate();
                }
                for(Long id:ITEM_IDS) try(var statement=connection.prepareStatement("DELETE FROM item WHERE id=?")) {
                    statement.setLong(1,id); statement.executeUpdate();
                }
            }
        }
    }

    private static ConfigurableApplicationContext start(String url,String user,String password,long delay) {
        return new SpringApplicationBuilder(CampusMarketApplication.class,OrderHttpCheck.MockDependencies.class)
                .properties("spring.datasource.url="+url,"spring.datasource.username="+user,
                        "spring.datasource.password="+password)
                .run("--server.port=0","--m04.order.enabled=true",
                        "--m04.order.auto-complete.batch-size=2",
                        "--m04.order.auto-complete.initial-delay-ms="+delay,
                        "--m04.order.auto-complete.interval-ms=200");
    }
    private static long insert(TradeOrderRepository repository,long item,OrderStatus status,
                               LocalDateTime appointment,LocalDateTime buyerConfirmed,
                               LocalDateTime sellerConfirmed,LocalDateTime completedAt) {
        TradeOrder order=new TradeOrder(); order.setItemTitleSnapshot("测试商品"); order.setItemPriceSnapshot(new java.math.BigDecimal("12.50")); order.setItemCoverSnapshot("/uploads/test.jpg"); order.setItemId(item); order.setBuyerId(2L); order.setSellerId(1L);
        order.setStatus(status); order.setAppointTime(appointment); order.setAppointPlace("图书馆门口");
        order.setBuyerConfirmedAt(buyerConfirmed); order.setSellerConfirmedAt(sellerConfirmed);
        order.setCompletedAt(completedAt);
        long id=repository.insert(order); ORDER_IDS.add(id); return id;
    }
    private static int http(long id,String action,long actor) {
        try {
            HttpRequest request=HttpRequest.newBuilder(URI.create(base+"/api/v1/orders/"+id+"/"+action))
                    .header("X-M04-Test-User",Long.toString(actor)).PUT(HttpRequest.BodyPublishers.noBody()).build();
            HttpResponse<String> response=HTTP.send(request,HttpResponse.BodyHandlers.ofString());
            JSON.readTree(response.body()); return response.statusCode();
        } catch(Exception exception) { throw new RuntimeException(exception); }
    }
    private static String status(JdbcTemplate jdbc,long id) {
        return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,id);
    }
    private static String itemStatus(JdbcTemplate jdbc,long item) {
        return jdbc.queryForObject("SELECT status FROM item WHERE id=?",String.class,item);
    }
    private static long noticeCount(JdbcTemplate jdbc,long order,String event,long recipient) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=? AND recipient_id=?",
                Long.class,order,event,recipient);
    }
    private static long noticeTotal(JdbcTemplate jdbc,long order,String event) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=?",
                Long.class,order,event);
    }
    private static long autoNoticeCount(JdbcTemplate jdbc,long order) {
        return noticeCount(jdbc,order,"ORDER_AUTO_COMPLETED",1)
                + noticeCount(jdbc,order,"ORDER_AUTO_COMPLETED",2);
    }
    private static long completionNoticeTotal(JdbcTemplate jdbc,long order) {
        return noticeTotal(jdbc,order,"ORDER_COMPLETED")
                + noticeTotal(jdbc,order,"ORDER_AUTO_COMPLETED");
    }
    private static void check(boolean condition,String name) {
        if(!condition) throw new AssertionError(name); checks++;
    }
    private static String required(String name) {
        String value=System.getenv(name);
        if(value==null || value.isBlank()) throw new IllegalArgumentException(name+" is required");
        return value;
    }
}
