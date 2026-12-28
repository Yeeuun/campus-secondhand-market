package com.campusmarket.m04order.service;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m13block.service.BlockService;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.*;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in, isolated MySQL only. Deletes only the synthetic rows created by this test. */
@EnabledIfEnvironmentVariable(named="AC_MYSQL_TEST", matches="true")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
        "server.address=127.0.0.1", "spring.sql.init.mode=never", "m04.order.enabled=true",
        "m04.order.auto-complete.initial-delay-ms=86400000"})
class ACOrderBlockMySqlTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) {
        String url=System.getenv("AC_MYSQL_URL");
        if(url==null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cross_test(?:\\?.*)?"))
            throw new IllegalStateException("Only campus_market_cross_test is allowed");
        p.add("spring.datasource.url",()->url);
        p.add("spring.datasource.username",()->System.getenv("AC_MYSQL_USER"));
        p.add("spring.datasource.password",()->System.getenv("AC_MYSQL_PASSWORD"));
        p.add("spring.datasource.driver-class-name",()->"com.mysql.cj.jdbc.Driver");
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @Autowired UserDirectoryService users;
    @Autowired BlockService blocks;
    @Autowired OrderApplicationService orders;
    long buyer, seller, item;
    final String marker=UUID.randomUUID().toString();

    long insert(String sql, Object... args) {
        var key=new GeneratedKeyHolder();
        jdbc.update(c->{ var s=c.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            for(int i=0;i<args.length;i++) s.setObject(i+1,args[i]);
            return s; },key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }
    @BeforeEach void seed() {
        assertEquals("campus_market_cross_test",jdbc.queryForObject("SELECT DATABASE()",String.class));
        buyer=insert("INSERT INTO `user`(email,nickname,registered_at,updated_at) VALUES(?,?,NOW(6),NOW(6))", "ac-b-"+marker+"@example.test","AC buyer");
        seller=insert("INSERT INTO `user`(email,nickname,registered_at,updated_at) VALUES(?,?,NOW(6),NOW(6))", "ac-s-"+marker+"@example.test","AC seller");
        long category=jdbc.queryForObject("SELECT MIN(id) FROM category",Long.class);
        item=insert("INSERT INTO item(seller_id,category_id,title,price,`condition`,description,status,audit_status) VALUES(?,?,?,10,1,'synthetic','on_sale','pending')",seller,category,"AC "+marker);
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(?,'/uploads/ac-test.jpg',1)",item);
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(?,?,?,'AC test',NOW(6),NOW(6))",item,buyer,seller);
    }
    @AfterEach void clean() {
        SecurityContextHolder.clearContext();
        if(item>0) {
            jdbc.update("DELETE FROM message WHERE conversation_id IN (SELECT id FROM conversation WHERE item_id=?)",item);
            jdbc.update("DELETE FROM trade_order WHERE item_id=?",item);
            jdbc.update("DELETE FROM conversation WHERE item_id=?",item);
            jdbc.update("DELETE FROM item_image WHERE item_id=?",item);
            jdbc.update("DELETE FROM item WHERE id=?",item);
        }
        if(buyer>0 && seller>0) jdbc.update("DELETE FROM user_block WHERE (blocker_id=? AND blocked_id=?) OR (blocker_id=? AND blocked_id=?)",buyer,seller,seller,buyer);
        if(buyer>0) jdbc.update("DELETE FROM `user` WHERE id=?",buyer);
        if(seller>0) jdbc.update("DELETE FROM `user` WHERE id=?",seller);
    }
    void actor(long id) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(id),null,List.of()));
    }
    long create() {
        actor(buyer);
        try { return orders.create(new CreateOrderRequest(item,OrderBusinessClock.now().plusDays(1),"library")).orderId(); }
        finally { SecurityContextHolder.clearContext(); }
    }
    void block(long from,long to) {
        actor(from); try { blocks.block(to); } finally { SecurityContextHolder.clearContext(); }
    }
    void unblock(long from,long to) {
        actor(from); try { blocks.unblock(to); } finally { SecurityContextHolder.clearContext(); }
    }
    String status(long id) { return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,id); }
    void accept(long id) { actor(seller); try { orders.accept(id); } finally { SecurityContextHolder.clearContext(); } }

    @Test void directionsAndOrderTransitions() {
        block(seller,buyer);
        assertThrows(OrderApplicationService.OrderUserBlockedException.class,this::create);
        unblock(seller,buyer);
        block(buyer,seller);
        assertThrows(OrderApplicationService.OrderUserBlockedException.class,this::create);
        unblock(buyer,seller);
        long rejected=create();
        block(buyer,seller); actor(seller);
        try { orders.reject(rejected); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("rejected",status(rejected));
        unblock(buyer,seller);
        long cancelled=create();
        block(seller,buyer); actor(buyer);
        try { orders.cancel(cancelled); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("cancelled",status(cancelled));
        unblock(seller,buyer);
        long id=create();
        block(seller,buyer); block(buyer,seller); unblock(buyer,seller);
        assertThrows(OrderApplicationService.OrderUserBlockedException.class,()->accept(id));
        assertEquals("pending_confirm",status(id));
        unblock(seller,buyer); accept(id);
        assertEquals("pending_trade",status(id));
        block(buyer,seller);
        actor(buyer); try { orders.complete(id); } finally { SecurityContextHolder.clearContext(); }
        actor(seller); try { orders.complete(id); } finally { SecurityContextHolder.clearContext(); }
        assertEquals("completed",status(id));
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id IN (SELECT id FROM conversation WHERE item_id=?) AND msg_type='system_notice'",Integer.class,item)>0);
    }
    @Test void blockWinsConcurrentAcceptance() throws Exception {
        long id=create();
        var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        var tx=new TransactionTemplate(manager); tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED); tx.setTimeout(12);
        try {
            var blocking=pool.submit(()->tx.execute(s->{ block(buyer,seller); locked.countDown();
                try { if(!release.await(8,TimeUnit.SECONDS)) throw new IllegalStateException("release timeout"); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                return true; }));
            assertTrue(locked.await(8,TimeUnit.SECONDS));
            var started=new CountDownLatch(1);
            var accepting=pool.submit(()->{started.countDown(); accept(id); return true;});
            assertTrue(started.await(8,TimeUnit.SECONDS));
            try { assertThrows(TimeoutException.class,()->accepting.get(250,TimeUnit.MILLISECONDS)); }
            finally { release.countDown(); }
            assertTrue(blocking.get(8,TimeUnit.SECONDS));
            var failure=assertThrows(ExecutionException.class,()->accepting.get(8,TimeUnit.SECONDS));
            assertInstanceOf(OrderApplicationService.OrderUserBlockedException.class,failure.getCause());
            assertEquals("pending_confirm",status(id));
        } finally { release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }
    @Test void acceptanceWinsConcurrentBlock() throws Exception {
        long id=create();
        var locked=new CountDownLatch(1); var release=new CountDownLatch(1); var started=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        var tx=new TransactionTemplate(manager); tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED); tx.setTimeout(12);
        try {
            var accepting=pool.submit(()->tx.execute(s->{ accept(id); locked.countDown();
                try { if(!release.await(8,TimeUnit.SECONDS)) throw new IllegalStateException("release timeout"); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                return true; }));
            assertTrue(locked.await(8,TimeUnit.SECONDS));
            var blocking=pool.submit(()->{started.countDown(); block(buyer,seller); return true;});
            assertTrue(started.await(8,TimeUnit.SECONDS));
            try { assertThrows(TimeoutException.class,()->blocking.get(250,TimeUnit.MILLISECONDS)); }
            finally { release.countDown(); }
            assertTrue(accepting.get(8,TimeUnit.SECONDS)); assertTrue(blocking.get(8,TimeUnit.SECONDS));
            assertEquals("pending_trade",status(id)); assertTrue(blocks.isEitherBlocked(buyer,seller));
        } finally { release.countDown(); pool.shutdownNow(); pool.awaitTermination(10,TimeUnit.SECONDS); }
    }
}
