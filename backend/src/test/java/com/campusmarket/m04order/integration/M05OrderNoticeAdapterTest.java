package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.service.OrderNoticeCommand;
import com.campusmarket.m04order.service.OrderNoticeEventType;
import com.campusmarket.m05message.service.OrderNoticeService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class M05OrderNoticeAdapterTest {
    @Test void mapsEveryEventAndReturnsConversationId() {
        var service = mock(OrderNoticeService.class);
        var adapter = new M05OrderNoticeAdapter(service);
        assertEquals(12, OrderNoticeEventType.values().length);
        assertEquals(OrderNoticeEventType.values().length, com.campusmarket.m05message.service.OrderNoticeEventType.values().length);
        for (var event : OrderNoticeEventType.values()) {
            var expected = new com.campusmarket.m05message.service.OrderNoticeCommand(1, 2, 3, 4, 4,
                    com.campusmarket.m05message.service.OrderNoticeEventType.valueOf(event.name()));
            when(service.sendOrderNotice(expected)).thenReturn(42L);
            assertEquals(42L, adapter.sendOrderNotice(new OrderNoticeCommand(1, 2, 3, 4, 4, event)));
            verify(service).sendOrderNotice(expected);
        }
    }
    @Test void propagatesFailureAndRequiresM05Transaction() throws Exception {
        var service = mock(OrderNoticeService.class);
        var adapter = new M05OrderNoticeAdapter(service);
        when(service.sendOrderNotice(any())).thenThrow(new IllegalStateException("failure"));
        assertThrows(IllegalStateException.class, () -> adapter.sendOrderNotice(
                new OrderNoticeCommand(1, 2, 3, 4, 3, OrderNoticeEventType.ORDER_CREATED)));
        var method = OrderNoticeService.class.getMethod("sendOrderNotice", com.campusmarket.m05message.service.OrderNoticeCommand.class);
        assertEquals(Propagation.MANDATORY, method.getAnnotation(Transactional.class).propagation());
    }
}
