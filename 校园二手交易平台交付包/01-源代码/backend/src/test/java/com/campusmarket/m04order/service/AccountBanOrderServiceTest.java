package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountBanOrderServiceTest {
    JdbcTemplate jdbc;
    TradeOrderRepository repository;
    AccountBanOrderService service;
    TransactionTemplate tx;
    DataSourceTransactionManager manager;

    @BeforeEach void setup() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE trade_order (id BIGINT PRIMARY KEY,item_id BIGINT,item_title_snapshot VARCHAR(40),item_price_snapshot DECIMAL(10,2),item_cover_snapshot VARCHAR(255),buyer_id BIGINT,seller_id BIGINT,status VARCHAR(20),appoint_time TIMESTAMP,appoint_place VARCHAR(100),agreed_at TIMESTAMP,buyer_confirmed_at TIMESTAMP,seller_confirmed_at TIMESTAMP,completed_at TIMESTAMP,cancel_by VARCHAR(16),cancel_reason VARCHAR(200),cancelled_at TIMESTAMP,created_at TIMESTAMP,updated_at TIMESTAMP)");
        repository = spy(new TradeOrderRepository(jdbc)); service = new AccountBanOrderService(repository);
        manager = new DataSourceTransactionManager(source); tx = new TransactionTemplate(manager);
        insert(1,10,1,2,"pending_confirm"); insert(2,11,3,1,"pending_trade");
        insert(3,12,1,4,"completed"); insert(4,13,1,4,"rejected"); insert(5,14,1,4,"cancelled");
    }
    void insert(long id,long item,long buyer,long seller,String status) {
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status) VALUES(?,?,?,?,?)",id,item,buyer,seller,status);
    }
    @Test void candidatesAndSilentCancellation() {
        var candidates = service.collectBanOrderCandidates(1);
        assertEquals(List.of(1L,2L), candidates.stream().map(AccountBanOrderService.BanOrderCandidate::orderId).toList());
        assertEquals(1, service.collectBanOrderCandidates(2).size());
        assertTrue(service.collectBanOrderCandidates(9).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.collectBanOrderCandidates(0));
        tx.executeWithoutResult(s -> {
            var token = service.lockBanOrders(1,List.of(candidates.get(1),candidates.get(0),candidates.get(0)),List.of(10L,11L));
            assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"reason"));
            assertEquals(2,service.verifyBanScope(1,token,List.of(1L,2L,3L)).size());
            var result = service.cancelForAccountBan(1,token," reason ");
            assertEquals(List.of(1L,2L),result.cancelledOrders().stream().map(AccountBanOrderService.CancelledOrder::orderId).toList());
            assertEquals(List.of(11L),result.sellerPendingTradeItemIds());
            assertEquals(OrderStatus.PENDING_TRADE,result.cancelledOrders().get(1).previousStatus());
            LocalDateTime time=result.cancelledOrders().get(0).cancelledAt();
            assertEquals(time,result.cancelledOrders().get(1).cancelledAt());
            assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"reason"));
        });
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE status='cancelled' AND cancel_by='system' AND cancel_reason='reason'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE status='completed'",Integer.class));
    }
    @Test void conflictAndTokenIsolation() {
        var candidates=service.collectBanOrderCandidates(1);
        var old=new AtomicReference<AccountBanOrderService.LockedScope>();
        tx.executeWithoutResult(s -> {
            var token=service.lockBanOrders(1,candidates,List.of(10L,11L)); old.set(token);
            assertThrows(AccountBanOrderService.BanScopeConflictException.class, () -> service.verifyBanScope(1,token,List.of(1L,2L)));
            assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"x"));
            assertThrows(IllegalStateException.class, () -> service.verifyBanScope(2,token,List.of(1L,2L,3L)));
            var nested=new TransactionTemplate(manager); nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            nested.executeWithoutResult(n -> assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"x")));
            assertThrows(IllegalStateException.class, () -> service.verifyBanScope(1,token,List.of(1L,2L,3L)));
        });
        tx.executeWithoutResult(s -> assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,old.get(),"x")));
        assertThrows(IllegalStateException.class, () -> service.lockBanOrders(1,candidates,List.of(10L,11L)));
        var readOnly=new TransactionTemplate(manager); readOnly.setReadOnly(true);
        readOnly.executeWithoutResult(s -> assertThrows(IllegalStateException.class, () -> service.lockBanOrders(1,candidates,List.of(10L,11L))));
    }
    @Test void newCandidateAndFailureRollback() {
        var initial=service.collectBanOrderCandidates(1);
        tx.executeWithoutResult(s -> {
            var token=service.lockBanOrders(1,initial,List.of(10L,11L));
            insert(6,15,1,2,"pending_confirm");
            assertThrows(AccountBanOrderService.BanScopeConflictException.class, () -> service.verifyBanScope(1,token,List.of(1L,2L,3L)));
            assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"x"));
            s.setRollbackOnly();
        });
        doReturn(false).when(repository).cancel(eq(2L),any(),any(),anyString(),any());
        assertThrows(AccountBanOrderService.BanScopeConflictException.class, () -> tx.executeWithoutResult(s -> {
            var token=service.lockBanOrders(1,initial,List.of(10L,11L));
            service.verifyBanScope(1,token,List.of(1L,2L,3L));
            service.cancelForAccountBan(1,token,"x");
        }));
        assertEquals("pending_confirm",jdbc.queryForObject("SELECT status FROM trade_order WHERE id=1",String.class));
    }
    @Test void terminalCandidateIsSkippedAndRollbackInvalidatesToken() {
        var candidates=service.collectBanOrderCandidates(1);
        jdbc.update("UPDATE trade_order SET status='completed' WHERE id=1");
        var saved=new AtomicReference<AccountBanOrderService.LockedScope>();
        tx.executeWithoutResult(s -> {
            var token=service.lockBanOrders(1,candidates,List.of(10L,11L)); saved.set(token);
            assertEquals(List.of(2L),service.verifyBanScope(1,token,List.of(1L,2L,3L)).stream().map(AccountBanOrderService.BanOrderCandidate::orderId).toList());
            assertEquals(List.of(2L),service.cancelForAccountBan(1,token,"x").cancelledOrders().stream().map(AccountBanOrderService.CancelledOrder::orderId).toList());
            s.setRollbackOnly();
        });
        assertEquals("pending_trade",jdbc.queryForObject("SELECT status FROM trade_order WHERE id=2",String.class));
        tx.executeWithoutResult(s -> assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,saved.get(),"x")));
    }
    @Test void savepointRollbackInvalidatesScope() {
        tx.executeWithoutResult(s -> {
            var token=service.lockBanOrders(1,service.collectBanOrderCandidates(1),List.of(10L,11L));
            service.verifyBanScope(1,token,List.of(1L,2L,3L));
            var nested=new TransactionTemplate(manager);
            nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
            nested.executeWithoutResult(n -> n.setRollbackOnly());
            assertThrows(IllegalStateException.class, () -> service.cancelForAccountBan(1,token,"x"));
        });
    }
}
