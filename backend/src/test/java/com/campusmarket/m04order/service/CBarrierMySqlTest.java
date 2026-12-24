package com.campusmarket.m04order.service;

import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.*;
import com.campusmarket.m02item.repository.*;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m05message.service.*;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.integration.*;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.integration.ab.*;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(CBarrierMySqlTest.Config.class)
@TestPropertySource(properties="m04.order.enabled=true")
@EnabledIfEnvironmentVariable(named="C_BARRIER_MYSQL_TEST", matches="true")
class CBarrierMySqlTest {
    @Configuration
    @EnableTransactionManagement
    @Import({AccountRepository.class, CurrentUserService.class, UserDirectoryService.class,
        ItemRepository.class, ItemImageRepository.class, ItemService.class, M01AccountStatusAdapter.class,
        M02ItemMessagingAdapter.class, ConversationEligibilityService.class,
        OrderNotificationService.class, OrderNoticeService.class,
        M01OrderIdentityAdapter.class, M02OrderItemAdapter.class, M05OrderConversationAdapter.class,
        M05OrderNoticeAdapter.class, OrderLockingService.class, OrderApplicationService.class,
        OrderModuleCollaborationService.class, OrderAutoCompletionService.class, AccountBanOrderService.class})
    static class Config {
        @Bean DriverManagerDataSource dataSource() {
            String url=System.getenv("C_BARRIER_MYSQL_URL");
            if(url==null || !url.matches("jdbc:mysql://127[.]0[.]0[.]1:3306/campus_market_c_barrier_repro2_test(?:\\?.*)?"))
                throw new IllegalStateException("Dedicated C test database required");
            return new DriverManagerDataSource(url,System.getenv("C_BARRIER_MYSQL_USER"),System.getenv("C_BARRIER_MYSQL_PASSWORD"));
        }
        @Bean JdbcTemplate jdbc(DriverManagerDataSource ds) { return new JdbcTemplate(ds); }
        @Bean PlatformTransactionManager transactionManager(DriverManagerDataSource ds) {
            return new DataSourceTransactionManager(ds);
        }
        // Subscription publication is outside these order barrier tests.
        @Bean com.campusmarket.m02item.service.SubscriptionMatchPort subscriptionMatchPort() {
            return new com.campusmarket.m02item.service.SubscriptionMatchPort() {
                public List<String> semanticKeywordsOutsideTransaction(String title,String description) { return List.of(); }
                public List<Long> matchRecipientIds(long seller,Long category,java.math.BigDecimal price,String title,String description,List<String> keywords) { return List.of(); }
                public List<Long> excludeBlockedRecipients(long seller,List<Long> ids) { return List.of(); }
            };
        }
        @Bean com.campusmarket.m02item.service.SubscriptionNotificationPort subscriptionNotificationPort() {
            return (seller,item,title,ids) -> { if (!ids.isEmpty()) throw new IllegalStateException("Unexpected subscription recipients"); return 0; };
        }
        // These barrier cases do not create blocks; real block concurrency is tested separately.
        @Bean OrderBlockPort orderBlockPort() { return (first,second) -> false; }
        @Bean Clock clock() { return Clock.systemUTC(); }
        @Bean MessageRepository messages(JdbcTemplate jdbc) { return new FaultMessages(jdbc); }
        @Bean TradeOrderRepository orders(JdbcTemplate jdbc) { return new TracedOrders(jdbc); }
    }
    static class FaultMessages extends MessageRepository {
        static final ThreadLocal<int[]> FAIL=new ThreadLocal<>();
        static volatile CyclicBarrier NOTICE_BARRIER;
        @Override public Notice notice(String key) {
            Notice found=super.notice(key);
            var barrier=NOTICE_BARRIER;
            if(barrier!=null && (key.contains(":ORDER_CREATED:") || key.contains(":ORDER_AUTO_COMPLETED:") || key.contains(":ITEM_OFF_SHELF_CLOSED:"))) {
                try { barrier.await(6,TimeUnit.SECONDS); }
                catch(Exception e) { throw new IllegalStateException("Notice synchronization failed",e); }
            }
            return found;
        }
        FaultMessages(JdbcTemplate jdbc) { super(jdbc); }
        @Override public void notice(long conversation,long recipient,String key,String content,Instant now) {
            int[] counter=FAIL.get();
            if(counter!=null && ++counter[0]==2) throw new IllegalStateException("Injected second notice failure");
            super.notice(conversation,recipient,key,content,now);
        }
    }
    static class TracedOrders extends TradeOrderRepository {
        static final ThreadLocal<List<Long>> TRACE=new ThreadLocal<>();
        TracedOrders(JdbcTemplate jdbc) { super(jdbc); }
        @Override public Optional<com.campusmarket.m04order.entity.TradeOrder> findByIdForUpdate(long id) {
            if(TRACE.get()!=null) TRACE.get().add(id);
            return super.findByIdForUpdate(id);
        }
    }
    @org.springframework.beans.factory.annotation.Autowired JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Autowired PlatformTransactionManager manager;
    @org.springframework.beans.factory.annotation.Autowired OrderApplicationService app;
    @org.springframework.beans.factory.annotation.Autowired OrderModuleCollaborationService collaboration;
    @org.springframework.beans.factory.annotation.Autowired OrderAutoCompletionService auto;
    @org.springframework.beans.factory.annotation.Autowired AccountBanOrderService bans;
    @org.springframework.beans.factory.annotation.Autowired UserDirectoryService users;
    @org.springframework.beans.factory.annotation.Autowired AccountRepository accounts;
    @org.springframework.beans.factory.annotation.Autowired M02OrderItemAdapter items;

    boolean initialized;
    @BeforeEach void seed() {
        try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
            assertEquals("MySQL",c.getMetaData().getDatabaseProductName());
            assertEquals("campus_market_c_barrier_repro2_test",c.getCatalog());
        } catch(Exception e) { throw new RuntimeException(e); }
        for(String table:List.of("message","conversation","trade_order","item_image","item","`user`"))
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
        initialized=true;
        for(long id=101;id<=104;id++)
            jdbc.update("INSERT INTO `user`(id,email,nickname,registered_at,updated_at) VALUES(?,?,?,NOW(6),NOW(6))",
                    id,"c-barrier-"+id+"@example.test","user"+id);
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status) VALUES(201,101,1,'test',10,1,'on_sale')");
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(201,'/uploads/test.jpg',1)");
        for(long buyer=102;buyer<=104;buyer++)
            jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(201,?,101,'test',NOW(6),NOW(6))",buyer);
    }
    @AfterEach void clean() {
        FaultMessages.FAIL.remove(); FaultMessages.NOTICE_BARRIER=null; TracedOrders.TRACE.remove(); SecurityContextHolder.clearContext();
        if(!initialized) return;
        jdbc.update("DELETE FROM message WHERE conversation_id IN (SELECT id FROM conversation WHERE item_id IN (201,202))");
        jdbc.update("DELETE FROM trade_order WHERE item_id IN (201,202)");
        jdbc.update("DELETE FROM conversation WHERE item_id IN (201,202)");
        jdbc.update("DELETE FROM item_image WHERE item_id IN (201,202)");
        jdbc.update("DELETE FROM item WHERE id IN (201,202)");
        jdbc.update("DELETE FROM `user` WHERE id BETWEEN 101 AND 105");
    }
    void actor(long id) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CurrentUserService.Principal(id),null,List.of()));
    }
    TransactionTemplate tx() {
        var t=new TransactionTemplate(manager);
        t.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        t.setTimeout(12);
        return t;
    }
    long create(long buyer) {
        actor(buyer);
        try { return app.create(new CreateOrderRequest(201L,OrderBusinessClock.now().plusDays(1),"library")).orderId(); }
        finally { SecurityContextHolder.clearContext(); }
    }
    String status(long id) { return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,id); }
    String itemStatus() { return jdbc.queryForObject("SELECT status FROM item WHERE id=201",String.class); }
    int count(String sql) { return jdbc.queryForObject(sql,Integer.class); }
    void ban(long id) {
        users.lockAll(List.of(id));
        assertTrue(accounts.updateStatus(id,"banned",Instant.now()));
    }
    static void await(CountDownLatch latch) {
        try { assertTrue(latch.await(8,TimeUnit.SECONDS),"Synchronization timed out"); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
    }
    void awaitDatabaseWait() throws Exception {
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(System.nanoTime()<until) {
            int n=jdbc.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE=w.ENGINE AND l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA='campus_market_c_barrier_repro2_test'",Integer.class);
            if(n>0) {
                var rows=jdbc.queryForList("SELECT l.OBJECT_NAME,l.INDEX_NAME,l.LOCK_TYPE,l.LOCK_MODE,l.LOCK_STATUS,l.LOCK_DATA,b.LOCK_MODE AS blocking_mode FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE=w.ENGINE AND l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID JOIN performance_schema.data_locks b ON b.ENGINE=w.ENGINE AND b.ENGINE_LOCK_ID=w.BLOCKING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA='campus_market_c_barrier_repro2_test'");
                try { java.nio.file.Files.writeString(java.nio.file.Path.of("target/c-barrier-lock-waits.txt"),rows.toString()+"\n",java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND); }
                catch(java.io.IOException e) { throw new RuntimeException(e); }
                return;
            }
            Thread.sleep(25);
        }
        fail("No observed InnoDB lock wait");
    }

    @Test void banFirstRejectsCreationForEitherParticipant() throws Exception {
        for(long target:new long[]{101,102}) {
            var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
            var pool=Executors.newFixedThreadPool(2);
            try {
                var banning=pool.submit(()->tx().execute(s->{ ban(target); locked.countDown(); await(release); return true; }));
                await(locked);
                var creating=pool.submit(()->create(102));
                try { awaitDatabaseWait(); } finally { release.countDown(); }
                banning.get(8,TimeUnit.SECONDS);
                var error=assertThrows(ExecutionException.class,()->creating.get(8,TimeUnit.SECONDS));
                assertInstanceOf(M01Exception.class,error.getCause());
                assertEquals("ACCOUNT_BANNED",((M01Exception)error.getCause()).code());
                assertEquals(0,count("SELECT COUNT(*) FROM trade_order"));
                assertEquals(0,count("SELECT COUNT(*) FROM message"));
            } finally {
                release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS);
                jdbc.update("UPDATE `user` SET status='active' WHERE id=?",target);
            }
        }
    }

    @Test void creationFirstMakesBanScopeConflictForEitherParticipant() throws Exception {
        for(long target:new long[]{101,102}) {
            var inserted=new CountDownLatch(1); var release=new CountDownLatch(1);
            var pool=Executors.newFixedThreadPool(2);
            try {
                var creating=pool.submit(()->tx().execute(s->{ long id=create(102); inserted.countDown(); await(release); return id; }));
                await(inserted);
                var banning=pool.submit(()->tx().execute(s->{
                    var candidates=bans.collectBanOrderCandidates(target);
                    assertTrue(candidates.isEmpty());
                    var token=bans.lockBanOrders(target,candidates,List.of());
                    users.lockAll(List.of(target));
                    bans.verifyBanScope(target,token,List.of(101L,102L));
                    return true;
                }));
                try { awaitDatabaseWait(); } finally { release.countDown(); }
                assertNotNull(creating.get(8,TimeUnit.SECONDS));
                var error=assertThrows(ExecutionException.class,()->banning.get(8,TimeUnit.SECONDS));
                assertInstanceOf(AccountBanOrderService.BanScopeConflictException.class,error.getCause());
                assertEquals(1,count("SELECT COUNT(*) FROM trade_order WHERE status='pending_confirm'"));
                assertEquals(1,count("SELECT COUNT(*) FROM message"));
            } finally {
                release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS);
            }
            jdbc.update("DELETE FROM message"); jdbc.update("DELETE FROM trade_order");
        }
    }

    @Test void acceptLocksInOrderAndSendsExactBatch() {
        long first=create(102), second=create(103), third=create(104);
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=102");
        actor(101);
        var trace=new ArrayList<Long>(); TracedOrders.TRACE.set(trace);
        try { app.accept(third); } finally { TracedOrders.TRACE.remove(); SecurityContextHolder.clearContext(); }
        assertEquals(List.of(first,second,third),trace);
        assertEquals("pending_trade",status(third)); assertEquals("cancelled",status(first)); assertEquals("cancelled",status(second));
        assertEquals("sold",itemStatus());
        assertEquals(3,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ORDER_ACCEPTED:%' OR event_key LIKE '%:OTHER_REQUEST_CLOSED:%'"));
        assertEquals(1,count("SELECT COUNT(*) FROM message WHERE recipient_id=104 AND event_key LIKE '%:ORDER_ACCEPTED:%'"));
        assertEquals(1,count("SELECT COUNT(*) FROM message WHERE recipient_id=102 AND event_key LIKE '%:OTHER_REQUEST_CLOSED:%'"));
        assertEquals(1,count("SELECT COUNT(*) FROM message WHERE recipient_id=103 AND event_key LIKE '%:OTHER_REQUEST_CLOSED:%'"));
    }

    @Test void acceptRejectsBannedActorOrTarget() {
        long id=create(102);
        actor(101);
        try {
            for(long target:new long[]{101,102}) {
                jdbc.update("UPDATE `user` SET status='banned' WHERE id=?",target);
                assertThrows(M01Exception.class,()->app.accept(id));
                assertEquals("pending_confirm",status(id)); assertEquals("on_sale",itemStatus());
                jdbc.update("UPDATE `user` SET status='active' WHERE id=?",target);
            }
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test void secondBatchNoticeFailureRollsBackAllWrites() {
        long first=create(102), second=create(103);
        int before=count("SELECT COUNT(*) FROM message");
        actor(101); FaultMessages.FAIL.set(new int[1]);
        try { assertThrows(IllegalStateException.class,()->app.accept(second)); }
        finally { FaultMessages.FAIL.remove(); SecurityContextHolder.clearContext(); }
        assertEquals("pending_confirm",status(first)); assertEquals("pending_confirm",status(second));
        assertEquals("on_sale",itemStatus()); assertEquals(before,count("SELECT COUNT(*) FROM message"));
    }

    @Test void missingConversationReturnsConflictAndRollsBack() {
        long first=create(102), second=create(103);
        jdbc.update("DELETE FROM message WHERE conversation_id IN (SELECT id FROM conversation WHERE item_id=201 AND buyer_id=102)");
        jdbc.update("DELETE FROM conversation WHERE item_id=201 AND buyer_id=102");

        int before=count("SELECT COUNT(*) FROM message");
        actor(101);
        try {
            var e=assertThrows(M05Exception.class,()->app.accept(second));
            assertEquals(409,e.status()); assertEquals("CONVERSATION_REQUIRED",e.code());
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals("pending_confirm",status(first)); assertEquals("pending_confirm",status(second));
        assertEquals("on_sale",itemStatus());
        assertEquals(before,count("SELECT COUNT(*) FROM message"));
    }

    @Test void rejectAndCancelUseCurrentAccountAndItemFacts() {
        long rejected=create(102);
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=102");
        actor(101);
        try { app.reject(rejected); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("rejected",status(rejected));
        jdbc.update("UPDATE `user` SET status='active' WHERE id=102");

        long buyerCancel=create(102);
        actor(101);
        try { app.accept(buyerCancel); } finally { SecurityContextHolder.clearContext(); }
        actor(102);
        try { app.cancel(buyerCancel); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("cancelled",status(buyerCancel)); assertEquals("on_sale",itemStatus());

        long sellerCancel=create(103);
        actor(101);
        try { app.accept(sellerCancel); } finally { SecurityContextHolder.clearContext(); }
        // The active seller may cancel even when the other participant is banned.
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=103");
        actor(101);
        try { app.cancel(sellerCancel); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("cancelled",status(sellerCancel)); assertEquals("on_sale",itemStatus());
        jdbc.update("UPDATE `user` SET status='active' WHERE id=103");

        long bannedSeller=create(104);
        actor(101);
        try { app.accept(bannedSeller); } finally { SecurityContextHolder.clearContext(); }
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=101");
        actor(104);
        try { app.cancel(bannedSeller); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("cancelled",status(bannedSeller));
        assertEquals("off_shelf",itemStatus());
    }

    @Test void completionAndAutomaticCompletionPermitBannedRecipients() {
        long id=create(102);
        actor(101);
        try { app.accept(id); } finally { SecurityContextHolder.clearContext(); }
        actor(102);
        try { app.complete(id); } finally { SecurityContextHolder.clearContext(); }
        actor(101);
        try { app.complete(id); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("completed",status(id));
        assertEquals(2,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ORDER_COMPLETED:%'"));

        jdbc.update("UPDATE item SET status='on_sale' WHERE id=201");
        long due=create(103);
        actor(101);
        try { app.accept(due); } finally { SecurityContextHolder.clearContext(); }
        var rawNow=OrderBusinessClock.now();
        var now=rawNow.withNano(rawNow.getNano()/1000*1000);
        jdbc.update("UPDATE trade_order SET appoint_time=? WHERE id=?",java.sql.Timestamp.valueOf(now.minusHours(72)),due);
        jdbc.update("UPDATE `user` SET status='banned' WHERE id IN (101,103)");
        assertFalse(auto.completeIfDue(due,now.minusSeconds(1)));
        assertTrue(auto.completeIfDue(due,now));
        assertFalse(auto.completeIfDue(due,now));
        assertEquals("completed",status(due));
        assertEquals(2,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ORDER_AUTO_COMPLETED:%'"));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE id=? AND buyer_confirmed_at IS NULL AND seller_confirmed_at IS NULL",Integer.class,due));
    }

    @Test void adminCancellationRequiresExplicitReadCommittedForRestoration() {
        long id=create(102);
        actor(101);
        try { app.accept(id); } finally { SecurityContextHolder.clearContext(); }
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=101");
        var rr=new TransactionTemplate(manager);
        rr.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThrows(IllegalStateException.class,()->rr.execute(s->collaboration.cancelByAdmin(id,"test")));
        assertEquals("pending_trade",status(id)); assertEquals("sold",itemStatus());
        tx().executeWithoutResult(s->collaboration.cancelByAdmin(id,"test"));
        assertEquals("cancelled",status(id)); assertEquals("off_shelf",itemStatus());
        assertEquals(2,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ADMIN_CANCELLED:%'"));
    }

    void offShelf() {
        tx().executeWithoutResult(s->{
            assertNotNull(items.lockById(201));
            jdbc.update("UPDATE item SET status='off_shelf',off_shelf_source='seller' WHERE id=201");
            collaboration.closePendingForOffShelf(201);
        });
    }

    @Test void singleItemOffShelfRollsBackOnPartialNoticeFailure() {
        long a=create(102), b=create(103);
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=102");
        int before=count("SELECT COUNT(*) FROM message");
        FaultMessages.FAIL.set(new int[1]);
        try { assertThrows(IllegalStateException.class,this::offShelf); }
        finally { FaultMessages.FAIL.remove(); }
        assertEquals("on_sale",itemStatus()); assertEquals("pending_confirm",status(a)); assertEquals("pending_confirm",status(b));
        assertEquals(before,count("SELECT COUNT(*) FROM message"));
        offShelf();
        assertEquals("off_shelf",itemStatus()); assertEquals("cancelled",status(a)); assertEquals("cancelled",status(b));
        assertEquals(2,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ITEM_OFF_SHELF_CLOSED:%'"));
    }

    @Test void banBeforeAcceptPreventsAcceptance() throws Exception {
        long id=create(102);
        var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var banning=pool.submit(()->tx().execute(s->{
                var candidates=bans.collectBanOrderCandidates(102);
                assertNotNull(items.lockById(201));
                var token=bans.lockBanOrders(102,candidates,List.of(201L));
                users.lockAll(List.of(101L,102L));
                bans.verifyBanScope(102,token,List.of(101L,102L));
                accounts.updateStatus(102,"banned",Instant.now());
                bans.cancelForAccountBan(102,token,"ban");
                locked.countDown(); await(release); return true;
            }));
            await(locked);
            var accepting=pool.submit(()->{
                actor(101);
                try { return app.accept(id); } finally { SecurityContextHolder.clearContext(); }
            });
            try { awaitDatabaseWait(); } finally { release.countDown(); }
            banning.get(8,TimeUnit.SECONDS);
            assertThrows(ExecutionException.class,()->accepting.get(8,TimeUnit.SECONDS));
            assertEquals("cancelled",status(id)); assertEquals("on_sale",itemStatus());
            assertEquals(0,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ORDER_ACCEPTED:%'"));
        } finally { release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    @Test void capturePlansForKeyLockingReads() throws Exception {
        long id=create(102);
        long conversation=jdbc.queryForObject("SELECT id FROM conversation WHERE item_id=201 AND buyer_id=102",Long.class);
        String event=jdbc.queryForObject("SELECT event_key FROM message LIMIT 1",String.class);
        var plans=new ArrayList<String>();
        for(String sql:List.of(
            "SELECT id FROM item WHERE id=201 FOR UPDATE",
            "SELECT id FROM trade_order WHERE item_id=201 AND buyer_id=102 AND status='pending_confirm' LIMIT 1 FOR UPDATE",
            "SELECT id FROM trade_order WHERE id="+id+" FOR UPDATE",
            "SELECT * FROM trade_order WHERE item_id=201 AND status='pending_confirm' ORDER BY id",
            "SELECT * FROM trade_order WHERE item_id=201 AND status='pending_confirm' ORDER BY id FOR UPDATE",
            "SELECT * FROM `user` WHERE id=102 FOR UPDATE",
            "SELECT * FROM conversation WHERE id="+conversation+" FOR UPDATE",
            "SELECT * FROM message WHERE event_key='" + event + "' FOR UPDATE")) {
            plans.add(sql);
            plans.add(jdbc.queryForList("EXPLAIN "+sql).toString());
        }
        java.nio.file.Files.write(java.nio.file.Path.of("target/c-barrier-plans.txt"),plans);
    }

    @Test void independentCreationsAvoidGapLockDeadlock() throws Exception {
        jdbc.update("INSERT INTO `user`(id,email,nickname,registered_at,updated_at) VALUES(105,'c-barrier-105@example.test','seller',NOW(6),NOW(6))");
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status) VALUES(202,105,1,'other',10,1,'on_sale')");
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(202,'/uploads/other.jpg',1)");
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(202,104,105,'other',NOW(6),NOW(6))");
        var pool=Executors.newFixedThreadPool(2);
        FaultMessages.NOTICE_BARRIER=new CyclicBarrier(2);
        try {
            var first=pool.submit(()->create(102));
            var second=pool.submit(()->{
                actor(104);
                try { return app.create(new CreateOrderRequest(202L,OrderBusinessClock.now().plusDays(1),"library")).orderId(); }
                finally { SecurityContextHolder.clearContext(); }
            });
            assertAll(() -> assertNotNull(first.get(10,TimeUnit.SECONDS)), () -> assertNotNull(second.get(10,TimeUnit.SECONDS)));
            assertEquals(2,count("SELECT COUNT(*) FROM trade_order"));
            assertEquals(2,count("SELECT COUNT(*) FROM message"));
        } finally { FaultMessages.NOTICE_BARRIER=null; pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    @Test void creationRejectsOuterRepeatableRead() {
        var rr=new TransactionTemplate(manager);
        rr.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThrows(IllegalStateException.class,()->rr.execute(s->create(102)));
        assertEquals(0,count("SELECT COUNT(*) FROM trade_order"));
        assertEquals(0,count("SELECT COUNT(*) FROM message"));
    }

    @Test void acceptBeforeBanIsRecheckedAndCancelled() throws Exception {
        long id=create(102);
        var accepted=new CountDownLatch(1); var release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var accepting=pool.submit(()->tx().execute(s->{
                actor(101);
                try { app.accept(id); accepted.countDown(); await(release); return true; }
                finally { SecurityContextHolder.clearContext(); }
            }));
            await(accepted);
            var banning=pool.submit(()->tx().execute(s->{
                var candidates=bans.collectBanOrderCandidates(102);
                assertEquals("pending_confirm",candidates.get(0).status().getValue());
                assertNotNull(items.lockById(201));
                var token=bans.lockBanOrders(102,candidates,List.of(201L));
                users.lockAll(List.of(101L,102L));
                var actual=bans.verifyBanScope(102,token,List.of(101L,102L));
                assertEquals("pending_trade",actual.get(0).status().getValue());
                accounts.updateStatus(102,"banned",Instant.now());
                var result=bans.cancelForAccountBan(102,token,"ban");
                assertEquals(1,result.cancelledOrders().size());
                // Test orchestration delegates item restoration to the real B adapter.
                items.restoreOnSaleIfSold(201);
                return true;
            }));
            try { awaitDatabaseWait(); } finally { release.countDown(); }
            assertTrue(accepting.get(8,TimeUnit.SECONDS));
            assertTrue(banning.get(8,TimeUnit.SECONDS));
            assertEquals("cancelled",status(id)); assertEquals("on_sale",itemStatus());
            assertEquals("banned",jdbc.queryForObject("SELECT status FROM `user` WHERE id=102",String.class));
        } finally { release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    @Test void activeActorIsRecheckedAfterWaitingForAccountCommit() throws Exception {
        long id=create(102);
        var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var banning=pool.submit(()->tx().execute(s->{ ban(101); locked.countDown(); await(release); return true; }));
            await(locked);
            var rejecting=pool.submit(()->{
                actor(101);
                try { return app.reject(id); } finally { SecurityContextHolder.clearContext(); }
            });
            try { awaitDatabaseWait(); } finally { release.countDown(); }
            banning.get(8,TimeUnit.SECONDS);
            var error=assertThrows(ExecutionException.class,()->rejecting.get(8,TimeUnit.SECONDS));
            assertInstanceOf(M01Exception.class,error.getCause());
            assertEquals("pending_confirm",status(id));
        } finally { release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    @Test void independentAutomaticCompletionsAvoidNoticeGapDeadlock() throws Exception {
        jdbc.update("INSERT INTO `user`(id,email,nickname,registered_at,updated_at) VALUES(105,'c-barrier-105@example.test','seller',NOW(6),NOW(6))");
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status) VALUES(202,105,1,'other',10,1,'on_sale')");
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(202,'/uploads/other.jpg',1)");
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(202,104,105,'other',NOW(6),NOW(6))");
        long first=create(102);
        actor(104);
        long second;
        try { second=app.create(new CreateOrderRequest(202L,OrderBusinessClock.now().plusDays(1),"library")).orderId(); }
        finally { SecurityContextHolder.clearContext(); }
        actor(101);
        try { app.accept(first); } finally { SecurityContextHolder.clearContext(); }
        actor(105);
        try { app.accept(second); } finally { SecurityContextHolder.clearContext(); }
        // Isolate the empty event-key index gap for the two independent transactions.
        jdbc.update("DELETE FROM message");
        var now=OrderBusinessClock.now();
        jdbc.update("UPDATE trade_order SET appoint_time=? WHERE id IN (?,?)",java.sql.Timestamp.valueOf(now.minusHours(73)),first,second);
        var pool=Executors.newFixedThreadPool(2);
        FaultMessages.NOTICE_BARRIER=new CyclicBarrier(2);
        try {
            var a=pool.submit(()->auto.completeIfDue(first,now));
            var b=pool.submit(()->auto.completeIfDue(second,now));
            assertAll(()->assertTrue(a.get(10,TimeUnit.SECONDS)),()->assertTrue(b.get(10,TimeUnit.SECONDS)));
            assertEquals(4,count("SELECT COUNT(*) FROM message"));
        } finally { FaultMessages.NOTICE_BARRIER=null; pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }

    void offShelfInTransaction(long item, int isolation, CyclicBarrier gate) {
        var t=new TransactionTemplate(manager);
        t.setIsolationLevel(isolation);
        t.setTimeout(12);
        t.executeWithoutResult(s->{
            assertNotNull(items.lockById(item));
            try { gate.await(6,TimeUnit.SECONDS); } catch(Exception e) { throw new IllegalStateException(e); }
            jdbc.update("UPDATE item SET status='off_shelf',off_shelf_source='seller' WHERE id=?",item);
            assertEquals(1,collaboration.closePendingForOffShelf(item));
        });
    }

    @Test void independentOffShelfTransactionsAtReadCommitted() throws Exception {
        checkOffShelfIsolation(TransactionDefinition.ISOLATION_READ_COMMITTED,false);
    }

    @Test void repeatableReadOffShelfContention() throws Exception {
        checkOffShelfIsolation(TransactionDefinition.ISOLATION_REPEATABLE_READ,true);
    }

    void checkOffShelfIsolation(int isolation,boolean allowDeadlock) throws Exception {
        jdbc.update("INSERT INTO `user`(id,email,nickname,registered_at,updated_at) VALUES(105,'c-barrier-105@example.test','seller',NOW(6),NOW(6))");
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status) VALUES(202,105,1,'other',10,1,'on_sale')");
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(202,'/uploads/other.jpg',1)");
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(202,104,105,'other',NOW(6),NOW(6))");
        for(long[] tuple:new long[][]{{201,102,101},{202,104,105}})
            jdbc.update("INSERT INTO trade_order(item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place) VALUES(?,'test',10,'/uploads/test.jpg',?,?,'pending_confirm',NOW(6)+INTERVAL 1 DAY,'library')",tuple[0],tuple[1],tuple[2]);
        var pool=Executors.newFixedThreadPool(2);
        var gate=new CyclicBarrier(2);
        try {
            var a=pool.submit(()->{offShelfInTransaction(201,isolation,gate); return true;});
            var b=pool.submit(()->{offShelfInTransaction(202,isolation,gate); return true;});
            int deadlocks=0, successes=0;
            for(var f:List.of(a,b)) {
                try { assertTrue(f.get(15,TimeUnit.SECONDS)); successes++; }
                catch(ExecutionException e) {
                    Throwable cause=e;
                    while(cause.getCause()!=null) cause=cause.getCause();
                    assertInstanceOf(java.sql.SQLException.class,cause);
                    assertEquals(1213,((java.sql.SQLException)cause).getErrorCode());
                    deadlocks++;
                }
            }
            if(!allowDeadlock) assertEquals(0,deadlocks);
            assertEquals(2,deadlocks+successes);
            java.nio.file.Files.writeString(java.nio.file.Path.of("target/c-barrier-offshelf-isolation.txt"),
                "isolation="+isolation+" successes="+successes+" deadlocks="+deadlocks+"\n",
                java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);
            assertEquals(successes,count("SELECT COUNT(*) FROM trade_order WHERE status='cancelled'"));
            assertEquals(successes,count("SELECT COUNT(*) FROM message WHERE event_key LIKE '%:ITEM_OFF_SHELF_CLOSED:%'"));
        } finally { pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }
}
