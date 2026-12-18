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
    @Test void batchDelegatesOnceWithExactEvents() {
        var service=mock(OrderNoticeService.class);
        var adapter=new M05OrderNoticeAdapter(service);
        var commands=java.util.List.of(new OrderNoticeCommand(1,2,3,4,3,OrderNoticeEventType.ORDER_ACCEPTED),
                new OrderNoticeCommand(5,2,6,4,6,OrderNoticeEventType.OTHER_REQUEST_CLOSED));
        when(service.sendOrderNotices(anyList())).thenReturn(java.util.List.of(10L,11L));
        assertEquals(java.util.List.of(10L,11L),adapter.sendOrderNotices(commands));
        verify(service).sendOrderNotices(argThat(batch -> batch.size()==2
                && batch.get(0).eventType()==com.campusmarket.m05message.service.OrderNoticeEventType.ORDER_ACCEPTED
                && batch.get(1).eventType()==com.campusmarket.m05message.service.OrderNoticeEventType.OTHER_REQUEST_CLOSED));
        verify(service,never()).sendOrderNotice(any());
    }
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
