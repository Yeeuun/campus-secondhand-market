package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderRemainingWriteLockTest {
    private static TradeOrder order(long id, long buyer, OrderStatus status) {
        var order = new TradeOrder();
        order.setId(id); order.setItemId(10L); order.setBuyerId(buyer); order.setSellerId(3L);
        order.setStatus(status);
        return order;
    }

    @Test void cancelLocksParticipantsAndRequiresOnlyActorActive() {
        var identity = mock(OrderIdentityPort.class);
        var orders = mock(TradeOrderRepository.class);
        var locking = mock(OrderLockingService.class);
        var notices = mock(OrderNoticePort.class);
        var order = order(5, 2, OrderStatus.PENDING_CONFIRM);
        when(identity.currentUserId()).thenReturn(2L);
        when(locking.lock(5)).thenReturn(new OrderLockingService.LockedOrder(
                new OrderItemPort.LockedItem(10, 3, "on_sale", "book", BigDecimal.ONE, "/cover"), order));
        when(orders.cancel(eq(5L), eq(OrderStatus.PENDING_CONFIRM), eq(CancelBy.BUYER), anyString(), any())).thenReturn(true);
        var service = new OrderApplicationService(identity, mock(OrderItemPort.class), orders, locking, notices, mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        service.cancel(5);
        var calls = inOrder(locking, identity, orders, notices);
        calls.verify(identity).currentUserId();
        calls.verify(locking).lock(5);
        calls.verify(identity).lockAccountsAndRequireActive(List.of(2L, 3L), List.of(2L));
        calls.verify(orders).cancel(eq(5L), eq(OrderStatus.PENDING_CONFIRM), eq(CancelBy.BUYER), anyString(), any());
        calls.verify(notices).sendOrderNotice(argThat(n -> n.eventType() == OrderNoticeEventType.BUYER_CANCELLED));
    }

    @Test void offShelfLocksAllParticipantsBeforeUpdatesAndSendsOneBatch() {
        var orders = mock(TradeOrderRepository.class);
        var identity = mock(OrderIdentityPort.class);
        var notices = mock(OrderNoticePort.class);
        when(orders.findPendingForItemForUpdate(10)).thenReturn(List.of(
                order(1, 7, OrderStatus.PENDING_CONFIRM), order(4, 2, OrderStatus.PENDING_CONFIRM),
                order(8, 7, OrderStatus.PENDING_CONFIRM)));
        when(orders.cancel(anyLong(), eq(OrderStatus.PENDING_CONFIRM), eq(CancelBy.SYSTEM), eq("商品已下架"), any())).thenReturn(true);
        var service = new OrderModuleCollaborationService(orders, null, null, notices, identity);
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertEquals(3, service.closePendingForOffShelf(10));
            var calls = inOrder(orders, identity, notices);
            calls.verify(orders).findPendingForItemForUpdate(10);
            calls.verify(identity).lockAccountsAndRequireActive(new java.util.TreeSet<>(List.of(2L, 3L, 7L)), List.of());
            for (long id : List.of(1L, 4L, 8L))
                calls.verify(orders).cancel(eq(id), eq(OrderStatus.PENDING_CONFIRM), eq(CancelBy.SYSTEM), eq("商品已下架"), any());
            calls.verify(notices).sendOrderNotices(argThat(ns -> ns.size() == 3
                    && ns.stream().allMatch(n -> n.eventType() == OrderNoticeEventType.ITEM_OFF_SHELF_CLOSED)
                    && ns.get(0).recipientId() == 7 && ns.get(1).recipientId() == 2));
            verify(notices, never()).sendOrderNotice(any());
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test void systemCompletionDoesNotRequireActiveParticipants() {
        var identity = mock(OrderIdentityPort.class);
        var orders = mock(TradeOrderRepository.class);
        var locking = mock(OrderLockingService.class);
        var notices = mock(OrderNoticePort.class);
        var order = order(5, 2, OrderStatus.PENDING_TRADE);
        var now = java.time.LocalDateTime.now();
        order.setAppointTime(now.minusHours(73));
        when(locking.lock(5)).thenReturn(new OrderLockingService.LockedOrder(
                new OrderItemPort.LockedItem(10, 3, "sold", "book", BigDecimal.ONE, "/cover"), order));
        when(orders.completeDue(eq(5L), eq(now), any())).thenReturn(true);
        assertTrue(new OrderAutoCompletionService(locking, orders, notices, identity).completeIfDue(5, now));
        var calls = inOrder(locking, identity, orders, notices);
        calls.verify(locking).lock(5);
        calls.verify(identity).lockAccountsAndRequireActive(List.of(2L, 3L), List.of());
        calls.verify(orders).completeDue(eq(5L), eq(now), any());
        calls.verify(notices, times(2)).sendOrderNotice(argThat(n -> n.eventType() == OrderNoticeEventType.ORDER_AUTO_COMPLETED));
    }

    @Test void rejectRequiresOnlySellerActiveBeforeUpdate() {
        var identity = mock(OrderIdentityPort.class);
        var orders = mock(TradeOrderRepository.class);
        var locking = mock(OrderLockingService.class);
        var notices = mock(OrderNoticePort.class);
        when(identity.currentUserId()).thenReturn(3L);
        when(locking.lock(5)).thenReturn(new OrderLockingService.LockedOrder(
                new OrderItemPort.LockedItem(10, 3, "on_sale", "book", BigDecimal.ONE, "/cover"),
                order(5, 2, OrderStatus.PENDING_CONFIRM)));
        when(orders.rejectPending(5)).thenReturn(true);
        var service = new OrderApplicationService(identity, mock(OrderItemPort.class), orders, locking, notices, mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        service.reject(5);
        var calls = inOrder(locking, identity, orders, notices);
        calls.verify(identity).currentUserId();
        calls.verify(locking).lock(5);
        calls.verify(identity).lockAccountsAndRequireActive(List.of(2L, 3L), List.of(3L));
        calls.verify(orders).rejectPending(5);
        calls.verify(notices).sendOrderNotice(argThat(n -> n.eventType() == OrderNoticeEventType.ORDER_REJECTED));
    }

    @Test void offShelfBatchFailureRollsBackAllChanges() {
        var ds = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE trade_order (id BIGINT PRIMARY KEY,item_id BIGINT,item_title_snapshot VARCHAR(40),item_price_snapshot DECIMAL(10,2),item_cover_snapshot VARCHAR(255),buyer_id BIGINT,seller_id BIGINT,status VARCHAR(20),appoint_time TIMESTAMP,appoint_place VARCHAR(100),agreed_at TIMESTAMP,buyer_confirmed_at TIMESTAMP,seller_confirmed_at TIMESTAMP,completed_at TIMESTAMP,cancel_by VARCHAR(16),cancel_reason VARCHAR(200),cancelled_at TIMESTAMP,created_at TIMESTAMP,updated_at TIMESTAMP)");
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status) VALUES(1,10,2,3,'pending_confirm'),(2,10,4,3,'pending_confirm'),(3,10,5,3,'completed')");
        var notices = mock(OrderNoticePort.class);
        when(notices.sendOrderNotices(anyList())).thenThrow(new IllegalStateException("notice failed"));
        var service = new OrderModuleCollaborationService(new TradeOrderRepository(jdbc), null, null, notices, mock(OrderIdentityPort.class));
        var tx = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds));
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> service.closePendingForOffShelf(10)));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE status='pending_confirm' AND cancel_by IS NULL", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE status='completed'", Integer.class));
    }
}
