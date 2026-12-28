package com.campusmarket.m04order.service;

import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Explicit opt-in to a local dedicated database; deletes only this run's marked fixtures. */
@EnabledIfEnvironmentVariable(named="CD_MYSQL_TEST", matches="true")
class AccountBanOrderMySqlTest {
    @Test void independentTransactionsAndRollback() throws Exception {
        var url=System.getenv("CD_MYSQL_URL");
        assertNotNull(url);
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cd_repro2_test(?:\\?.*)?"));
        var source=new DriverManagerDataSource(url,System.getenv("CD_MYSQL_USER"),System.getenv("CD_MYSQL_PASSWORD"));
        try(var check=source.getConnection()) {
            assertEquals("MySQL",check.getMetaData().getDatabaseProductName());
            assertEquals("campus_market_cd_repro2_test",check.getCatalog());
        }
        var jdbc=new JdbcTemplate(source);
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order",Integer.class),"Dedicated table must be empty");
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM message",Integer.class));
        var marker="ban-"+UUID.randomUUID();
        long base=870000000000000000L;
        long target=base+100;
        var manager=new DataSourceTransactionManager(source);
        var tx=new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        var repository=spy(new TradeOrderRepository(jdbc));
        var service=new AccountBanOrderService(repository);
        try {
            insert(jdbc,marker,base+1,11,target,target+1,"pending_confirm");
            insert(jdbc,marker,base+2,12,target+2,target,"pending_confirm");
            insert(jdbc,marker,base+3,13,target,target+1,"completed");
            var candidates=service.collectBanOrderCandidates(target);
            assertEquals(List.of(base+1,base+2),candidates.stream().map(AccountBanOrderService.BanOrderCandidate::orderId).toList());
            jdbc.update("UPDATE trade_order SET status='pending_trade' WHERE id=? AND test_marker=?",base+2,marker);
            var saved=new AtomicReference<AccountBanOrderService.LockedScope>();
            tx.executeWithoutResult(s -> {
                var token=service.lockBanOrders(target,List.of(candidates.get(1),candidates.get(0)),List.of(11L,12L));
                var lockOrder=inOrder(repository);
                lockOrder.verify(repository).findByIdForUpdate(base+1);
                lockOrder.verify(repository).findByIdForUpdate(base+2);
                saved.set(token);
                var locked=service.verifyBanScope(target,token,List.of(target,target+1,target+2));
                assertEquals("pending_trade",locked.get(1).status().getValue());
                var result=service.cancelForAccountBan(target,token,"  封禁测试  ");
                assertEquals(List.of(base+1,base+2),result.cancelledOrders().stream().map(AccountBanOrderService.CancelledOrder::orderId).toList());
                assertEquals(List.of(12L),result.sellerPendingTradeItemIds());
                assertNotNull(result.cancelledOrders().get(0).cancelledAt());
                assertEquals(result.cancelledOrders().get(0).cancelledAt(),result.cancelledOrders().get(1).cancelledAt());
                assertThrows(IllegalStateException.class,()->service.cancelForAccountBan(target,token,"x"));
                s.setRollbackOnly();
            });
            tx.executeWithoutResult(s -> assertThrows(IllegalStateException.class,()->service.cancelForAccountBan(target,saved.get(),"x")));
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE test_marker=? AND cancel_by IS NOT NULL",Integer.class,marker));
            tx.executeWithoutResult(s -> {
                var token=service.lockBanOrders(target,candidates,List.of(11L,12L));
                var separate=new TransactionTemplate(manager);
                separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                separate.executeWithoutResult(n -> insert(jdbc,marker,base+4,14,target,target+1,"pending_confirm"));
                assertThrows(AccountBanOrderService.BanScopeConflictException.class,()->service.verifyBanScope(target,token,List.of(target,target+1,target+2)));
                assertThrows(IllegalStateException.class,()->service.cancelForAccountBan(target,token,"x"));
                s.setRollbackOnly();
            });
            jdbc.update("DELETE FROM trade_order WHERE id=? AND test_marker=?",base+4,marker);
            jdbc.update("UPDATE trade_order SET status='completed' WHERE id=? AND test_marker=?",base+1,marker);
            tx.executeWithoutResult(s -> {
                var token=service.lockBanOrders(target,candidates,List.of(11L,12L));
                assertEquals(List.of(base+2),service.verifyBanScope(target,token,List.of(target,target+1,target+2)).stream().map(AccountBanOrderService.BanOrderCandidate::orderId).toList());
                assertEquals(1,service.cancelForAccountBan(target,token,"封禁测试").cancelledOrders().size());
                s.setRollbackOnly();
            });
            jdbc.update("UPDATE trade_order SET status='pending_confirm' WHERE id=? AND test_marker=?",base+1,marker);
            doReturn(false).when(repository).cancel(eq(base+2),any(),any(),anyString(),any());
            assertThrows(AccountBanOrderService.BanScopeConflictException.class,()->tx.executeWithoutResult(s -> {
                var token=service.lockBanOrders(target,candidates,List.of(11L,12L));
                service.verifyBanScope(target,token,List.of(target,target+1,target+2));
                service.cancelForAccountBan(target,token,"封禁测试");
            }));
            assertEquals("pending_confirm",jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,base+1));
            reset(repository);
            tx.executeWithoutResult(s -> {
                var token=service.lockBanOrders(target,candidates,List.of(11L,12L));
                service.verifyBanScope(target,token,List.of(target,target+1,target+2));
                var result=service.cancelForAccountBan(target,token,"封禁测试");
                assertEquals(2,result.cancelledOrders().size());
            });
            assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE test_marker=? AND status='cancelled' AND cancel_by='system' AND cancel_reason='封禁测试' AND cancelled_at IS NOT NULL",Integer.class,marker));
            assertEquals("completed",jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?",String.class,base+3));
            assertTrue(service.collectBanOrderCandidates(target).isEmpty());
            assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM message",Integer.class));
            var plan=jdbc.queryForList("EXPLAIN SELECT * FROM trade_order WHERE (buyer_id=? OR seller_id=?) AND status IN (?,?) ORDER BY id",target,target,"pending_confirm","pending_trade");
            Files.writeString(Path.of("target/ban-mysql-explain.txt"),plan.toString());
        } finally {
            jdbc.update("DELETE FROM trade_order WHERE test_marker=?",marker);
        }
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE test_marker=?",Integer.class,marker));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM message",Integer.class));
        Files.writeString(Path.of("target/ban-mysql-result.txt"),"PASS: dedicated MySQL fixtures cleaned; mixed roles, locked status changes, independent READ_COMMITTED conflict, rollback, silent cancel, seller items and token lifecycle.\n");
    }
    private static void insert(JdbcTemplate jdbc,String marker,long id,long item,long buyer,long seller,String status) {
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,test_marker) VALUES(?,?,?,?,?,?)",id,item,buyer,seller,status,marker);
    }
}
