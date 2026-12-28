package com.campusmarket.m04order.service;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderAcceptLockOrderTest {
    private static TradeOrder order(long id,long buyer,OrderStatus status) {
        var o=new TradeOrder(); o.setId(id); o.setItemId(10L); o.setBuyerId(buyer); o.setSellerId(3L);
        o.setStatus(status); o.setAppointTime(LocalDateTime.now().plusDays(1)); return o;
    }
    @Test void singleOrderStillUsesBatch() {
        var identity=mock(OrderIdentityPort.class); var items=mock(OrderItemPort.class);
        var orders=mock(TradeOrderRepository.class); var notices=mock(OrderNoticePort.class);
        when(identity.currentUserId()).thenReturn(3L);
        when(orders.findItemIdByOrderId(5)).thenReturn(Optional.of(10L));
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(orders.findPendingIdsForItem(10)).thenReturn(List.of(5L));
        when(orders.findByIdForUpdate(5)).thenReturn(Optional.of(order(5,2,OrderStatus.PENDING_CONFIRM)));
        when(orders.acceptPending(eq(5L),any())).thenReturn(true);
        var service=new OrderApplicationService(identity,items,orders,mock(OrderLockingService.class),notices,mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        assertEquals("pending_trade",service.accept(5).status());
        verify(notices).sendOrderNotices(argThat(cmds -> cmds.size()==1 && cmds.get(0).recipientId()==2));
    }
    @Test void allOrdersThenAllUsersThenOneBatch() {
        var identity=mock(OrderIdentityPort.class); var items=mock(OrderItemPort.class);
        var orders=mock(TradeOrderRepository.class); var notices=mock(OrderNoticePort.class);
        when(identity.currentUserId()).thenReturn(3L);
        when(orders.findItemIdByOrderId(5)).thenReturn(Optional.of(10L));
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(orders.findPendingIdsForItem(10)).thenReturn(List.of(1L,2L,5L));
        when(orders.findByIdForUpdate(1)).thenReturn(Optional.of(order(1,4,OrderStatus.PENDING_CONFIRM)));
        when(orders.findByIdForUpdate(2)).thenReturn(Optional.of(order(2,4,OrderStatus.COMPLETED)));
        when(orders.findByIdForUpdate(5)).thenReturn(Optional.of(order(5,2,OrderStatus.PENDING_CONFIRM)));
        when(orders.acceptPending(eq(5L),any())).thenReturn(true);
        when(orders.cancel(eq(1L),eq(OrderStatus.PENDING_CONFIRM),any(),anyString(),any())).thenReturn(true);
        var service=new OrderApplicationService(identity,items,orders,mock(OrderLockingService.class),notices,mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        assertEquals("pending_trade",service.accept(5).status());
        var calls=inOrder(items,orders,identity,notices);
        calls.verify(identity).currentUserId(); calls.verify(orders).findItemIdByOrderId(5);
        calls.verify(items).lockById(10); calls.verify(orders).findPendingIdsForItem(10);
        calls.verify(orders).findByIdForUpdate(1); calls.verify(orders).findByIdForUpdate(2); calls.verify(orders).findByIdForUpdate(5);
        calls.verify(identity).lockAccountsAndRequireActive(argThat(ids->List.copyOf(ids).equals(List.of(2L,3L,4L))),eq(List.of(3L,2L)));
        calls.verify(orders).acceptPending(eq(5L),any()); calls.verify(items).markSold(10);
        calls.verify(orders).cancel(eq(1L),eq(OrderStatus.PENDING_CONFIRM),any(),anyString(),any());
        calls.verify(notices).sendOrderNotices(argThat(cmds->cmds.size()==2
                && cmds.get(0).eventType()==OrderNoticeEventType.ORDER_ACCEPTED && cmds.get(0).recipientId()==2
                && cmds.get(1).eventType()==OrderNoticeEventType.OTHER_REQUEST_CLOSED && cmds.get(1).recipientId()==4));
        verify(notices,never()).sendOrderNotice(any());
        verify(orders,never()).cancel(eq(2L),any(),any(),anyString(),any());
    }
    @Test void locksAllButRejectsInactiveOnlyForRequiredParties() {
        var users=mock(UserDirectoryService.class);
        var adapter=new M01OrderIdentityAdapter(mock(CurrentUserService.class),users);
        var a=new UserDirectoryService.User(2,"",null,"active","user");
        var seller=new UserDirectoryService.User(3,"",null,"active","user");
        var banned=new UserDirectoryService.User(4,"",null,"banned","user");
        when(users.lockAll(anyCollection())).thenReturn(List.of(a,seller,banned));
        assertDoesNotThrow(()->adapter.lockAccountsAndRequireActive(List.of(4L,2L,3L,4L),List.of(2L,3L)));
        assertThrows(M01Exception.class,()->adapter.lockAccountsAndRequireActive(List.of(2L,3L,4L),List.of(4L,3L)));
        when(users.lockAll(anyCollection())).thenReturn(List.of(a,new UserDirectoryService.User(3,"",null,"banned","user"),banned));
        assertThrows(M01Exception.class,()->adapter.lockAccountsAndRequireActive(List.of(2L,3L,4L),List.of(2L,3L)));
    }
    @Test void batchFailureRollsBackOrdersAndItem() {
        var ds=new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:"+java.util.UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
        var jdbc=new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE item(id BIGINT PRIMARY KEY,status VARCHAR(20))");
        jdbc.execute("CREATE TABLE trade_order (id BIGINT PRIMARY KEY,item_id BIGINT,item_title_snapshot VARCHAR(40),item_price_snapshot DECIMAL(10,2),item_cover_snapshot VARCHAR(255),buyer_id BIGINT,seller_id BIGINT,status VARCHAR(20),appoint_time TIMESTAMP,appoint_place VARCHAR(100),agreed_at TIMESTAMP,buyer_confirmed_at TIMESTAMP,seller_confirmed_at TIMESTAMP,completed_at TIMESTAMP,cancel_by VARCHAR(16),cancel_reason VARCHAR(200),cancelled_at TIMESTAMP,created_at TIMESTAMP,updated_at TIMESTAMP)");
        jdbc.update("INSERT INTO item VALUES(10,'on_sale')");
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,appoint_time) VALUES(1,10,4,3,'pending_confirm',?),(5,10,2,3,'pending_confirm',?)",LocalDateTime.now().plusDays(1),LocalDateTime.now().plusDays(1));
        var identity=mock(OrderIdentityPort.class); when(identity.currentUserId()).thenReturn(3L);
        var items=mock(OrderItemPort.class);
        when(items.lockById(10)).thenAnswer(i->{ jdbc.queryForObject("SELECT status FROM item WHERE id=10 FOR UPDATE",String.class); return new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"); });
        doAnswer(i->{jdbc.update("UPDATE item SET status='sold' WHERE id=10"); return null;}).when(items).markSold(10);
        var notices=mock(OrderNoticePort.class); when(notices.sendOrderNotices(anyList())).thenThrow(new IllegalStateException("batch failed"));
        var service=new OrderApplicationService(identity,items,new TradeOrderRepository(jdbc),mock(OrderLockingService.class),notices,mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        var tx=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds));
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(s->service.accept(5)));
        assertEquals("on_sale",jdbc.queryForObject("SELECT status FROM item WHERE id=10",String.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE status='pending_confirm' AND cancel_by IS NULL",Integer.class));
    }
}
