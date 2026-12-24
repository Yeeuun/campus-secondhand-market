package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderBlockPort;
import com.campusmarket.m04order.service.OrderIdentityPort;
import com.campusmarket.m04order.service.OrderItemPort;
import com.campusmarket.m04order.service.OrderLockingService;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import com.campusmarket.m05message.service.OrderNoticeService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class M05OrderConversationAdapterTest {
    @Test void passesExactIdsAndReturnsBothResults() {
        var service = mock(ConversationEligibilityService.class);
        var adapter = new M05OrderConversationAdapter(service);
        when(service.hasPriorConversation(11, 22, 33)).thenReturn(true, false);
        assertTrue(adapter.hasConversation(11, 22, 33));
        assertFalse(adapter.hasConversation(11, 22, 33));
        verify(service, times(2)).hasPriorConversation(11, 22, 33);
        verifyNoMoreInteractions(service);
    }

    @Test void propagatesTheOriginalFailure() {
        var service = mock(ConversationEligibilityService.class);
        var failure = new IllegalStateException("query failed");
        when(service.hasPriorConversation(11, 22, 33)).thenThrow(failure);
        var adapter = new M05OrderConversationAdapter(service);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> adapter.hasConversation(11, 22, 33)));
    }

    @Test void followsTheSameEnabledConditionAsOrderServiceAndNoticeAdapter() {
        var runner = new ApplicationContextRunner().withUserConfiguration(Components.class)
                .withBean(ConversationEligibilityService.class, () -> mock(ConversationEligibilityService.class))
                .withBean(OrderNoticeService.class, () -> mock(OrderNoticeService.class))
                .withBean(OrderIdentityPort.class, () -> mock(OrderIdentityPort.class))
                .withBean(OrderItemPort.class, () -> mock(OrderItemPort.class))
                .withBean(TradeOrderRepository.class, () -> mock(TradeOrderRepository.class))
                .withBean(OrderLockingService.class, () -> mock(OrderLockingService.class))
                .withBean(OrderBlockPort.class, () -> mock(OrderBlockPort.class));
        runner.run(context -> {
            assertEquals(0, context.getBeansOfType(M05OrderConversationAdapter.class).size());
            assertEquals(0, context.getBeansOfType(M05OrderNoticeAdapter.class).size());
            assertEquals(0, context.getBeansOfType(OrderApplicationService.class).size());
        });
        runner.withPropertyValues("m04.order.enabled=false").run(context -> {
            assertEquals(0, context.getBeansOfType(M05OrderConversationAdapter.class).size());
            assertEquals(0, context.getBeansOfType(M05OrderNoticeAdapter.class).size());
            assertEquals(0, context.getBeansOfType(OrderApplicationService.class).size());
        });
        runner.withPropertyValues("m04.order.enabled=true").run(context -> {
            assertEquals(1, context.getBeansOfType(M05OrderConversationAdapter.class).size());
            assertEquals(1, context.getBeansOfType(M05OrderNoticeAdapter.class).size());
            assertEquals(1, context.getBeansOfType(OrderApplicationService.class).size());
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({M05OrderConversationAdapter.class, M05OrderNoticeAdapter.class, OrderApplicationService.class})
    static class Components {}
}
