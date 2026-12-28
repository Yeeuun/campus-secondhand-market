package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderCompletionContractTest {
    private final OrderIdentityPort identity = mock(OrderIdentityPort.class);
    private final TradeOrderRepository orders = mock(TradeOrderRepository.class);
    private final OrderLockingService locking = mock(OrderLockingService.class);
    private final OrderNoticePort notices = mock(OrderNoticePort.class);
    private final OrderBlockPort blocks = mock(OrderBlockPort.class);
    private final OrderApplicationService service = new OrderApplicationService(identity,
            mock(OrderItemPort.class), orders, locking, notices, mock(OrderConversationPort.class), blocks);
    private final TradeOrder order = new TradeOrder();

    private void locked(OrderStatus status) {
        order.setId(4001L);
        order.setItemId(2001L);
        order.setBuyerId(1001L);
        order.setSellerId(1002L);
        order.setStatus(status);
        when(locking.lock(4001L)).thenReturn(new OrderLockingService.LockedOrder(
                new OrderItemPort.LockedItem(2001L, 1002L, "sold", "book", BigDecimal.TEN, "/cover"), order));
    }

    @Test void buyerThenSellerCompletesOnceAndRepeatConfirmationDoesNotWriteAgain() {
        locked(OrderStatus.PENDING_TRADE);
        when(identity.currentUserId()).thenReturn(1001L, 1001L, 1002L, 1002L);
        when(orders.confirmBuyer(eq(4001L), any())).thenAnswer(call -> {
            order.setBuyerConfirmedAt(call.getArgument(1));
            return true;
        });
        when(orders.confirmSeller(eq(4001L), any())).thenAnswer(call -> {
            order.setSellerConfirmedAt(call.getArgument(1));
            return true;
        });
        when(orders.completeIfBothConfirmed(eq(4001L), any())).thenAnswer(call -> {
            order.setStatus(OrderStatus.COMPLETED);
            return true;
        });
        assertEquals("pending_trade", service.complete(4001L).status());
        assertNotNull(order.getBuyerConfirmedAt());
        assertNull(order.getSellerConfirmedAt());
        assertEquals("pending_trade", service.complete(4001L).status());
        assertEquals("completed", service.complete(4001L).status());
        assertEquals("completed", service.complete(4001L).status());
        verify(orders, times(1)).confirmBuyer(eq(4001L), any());
        verify(orders, times(1)).confirmSeller(eq(4001L), any());
        verify(orders, times(1)).completeIfBothConfirmed(eq(4001L), any());
        verify(notices, times(3)).sendOrderNotice(any());
        verifyNoInteractions(blocks);
    }

    @Test void outsiderAndClosedOrAutoCompletedOrdersCannotBeConfirmed() {
        locked(OrderStatus.PENDING_TRADE);
        when(identity.currentUserId()).thenReturn(1003L, 1001L, 1001L);
        assertThrows(OrderParticipantRules.ForbiddenException.class, () -> service.complete(4001L));
        order.setStatus(OrderStatus.CANCELLED);
        assertThrows(OrderApplicationService.OrderConflictException.class, () -> service.complete(4001L));
        // Scheduled completion records completedAt, but no participant confirmation timestamps.
        order.setStatus(OrderStatus.COMPLETED);
        order.setCompletedAt(LocalDateTime.now());
        assertThrows(OrderApplicationService.OrderConflictException.class, () -> service.complete(4001L));
        verify(orders, never()).confirmBuyer(anyLong(), any());
        verify(orders, never()).confirmSeller(anyLong(), any());
        verifyNoInteractions(notices, blocks);
    }
}
