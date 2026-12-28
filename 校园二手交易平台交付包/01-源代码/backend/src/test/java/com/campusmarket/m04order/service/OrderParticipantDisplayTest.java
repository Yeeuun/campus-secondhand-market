package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderParticipantDisplayTest {
    private final OrderIdentityPort identity = mock(OrderIdentityPort.class);
    private final TradeOrderRepository orders = mock(TradeOrderRepository.class);
    private final OrderApplicationService service = new OrderApplicationService(identity, null, orders,
            null, null, null, null);

    private TradeOrder order() {
        var row = new TradeOrder();
        row.setId(4L); row.setItemId(2L); row.setBuyerId(1L); row.setSellerId(1006L);
        row.setStatus(OrderStatus.PENDING_TRADE);
        return row;
    }

    @Test void authorizedListAndDetailIncludePublicNicknames() {
        when(identity.currentUserId()).thenReturn(1L);
        when(identity.publicNicknames(anyCollection())).thenReturn(Map.of(1L, "买家同学", 1006L, "卖家同学"));
        when(orders.findByBuyerId(1, 1, 3)).thenReturn(List.of(order()));
        when(orders.findById(4)).thenReturn(Optional.of(order()));
        var summary = service.list("buyer", 1, 3).items().get(0);
        assertEquals("卖家同学", summary.sellerNickname());
        assertEquals("买家同学", summary.buyerNickname());
        var detail = service.detail(4);
        assertEquals("卖家同学", detail.sellerNickname());
        assertEquals("买家同学", detail.buyerNickname());
    }

    @Test void unrelatedUserCannotResolveOrderParticipants() {
        when(identity.currentUserId()).thenReturn(9L);
        when(orders.findById(4)).thenReturn(Optional.of(order()));
        assertThrows(RuntimeException.class, () -> service.detail(4));
        verify(identity, never()).publicNicknames(anyCollection());
    }
}
