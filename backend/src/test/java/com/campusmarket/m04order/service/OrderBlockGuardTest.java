package com.campusmarket.m04order.service;

import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderBlockGuardTest {
    final OrderIdentityPort identity = mock(OrderIdentityPort.class);
    final OrderItemPort items = mock(OrderItemPort.class);
    final TradeOrderRepository orders = mock(TradeOrderRepository.class);
    final OrderNoticePort notices = mock(OrderNoticePort.class);
    final OrderConversationPort conversations = mock(OrderConversationPort.class);
    final OrderBlockPort blocks = mock(OrderBlockPort.class);
    final OrderApplicationService service = new OrderApplicationService(identity, items, orders,
            mock(OrderLockingService.class), notices, conversations, blocks);

    @Test void creationChecksBothDirectionsAfterAccountLocksBeforeWrites() {
        when(identity.currentUserId()).thenReturn(2L);
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(blocks.isEitherBlocked(2,3)).thenReturn(true);
        assertThrows(OrderApplicationService.OrderUserBlockedException.class, () ->
                service.create(new CreateOrderRequest(10L, LocalDateTime.now().plusDays(1), "library")));
        var calls = inOrder(identity, blocks);
        calls.verify(identity).lockAndRequireActiveAccounts(List.of(2L,3L));
        calls.verify(blocks).isEitherBlocked(2,3);
        verify(orders, never()).insert(any());
        verifyNoInteractions(conversations, notices);
    }

    @Test void acceptanceChecksAfterLocksAndDoesNotWriteWhenBlocked() {
        when(identity.currentUserId()).thenReturn(3L);
        when(orders.findItemIdByOrderId(5)).thenReturn(Optional.of(10L));
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(orders.findPendingIdsForItem(10)).thenReturn(List.of(5L));
        var order = new TradeOrder();
        order.setId(5L); order.setItemId(10L); order.setBuyerId(2L); order.setSellerId(3L);
        order.setStatus(OrderStatus.PENDING_CONFIRM); order.setAppointTime(LocalDateTime.now().plusDays(1));
        when(orders.findByIdForUpdate(5)).thenReturn(Optional.of(order));
        when(blocks.isEitherBlocked(2,3)).thenReturn(true);
        assertThrows(OrderApplicationService.OrderUserBlockedException.class, () -> service.accept(5));
        var calls = inOrder(identity, blocks);
        calls.verify(identity).lockAccountsAndRequireActive(new java.util.TreeSet<>(List.of(2L,3L)), List.of(3L,2L));
        calls.verify(blocks).isEitherBlocked(2,3);
        verify(orders, never()).acceptPending(anyLong(), any());
        verify(items, never()).markSold(anyLong());
        verifyNoInteractions(notices);
    }
}
