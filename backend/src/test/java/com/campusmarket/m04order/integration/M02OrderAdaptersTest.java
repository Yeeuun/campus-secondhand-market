package com.campusmarket.m04order.integration;

import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.service.ItemTradePort;
import com.campusmarket.m02item.service.OrderClosePort;
import com.campusmarket.m02item.service.OrderQueryPort;
import com.campusmarket.m02item.service.PendingTradeQueryPort;
import com.campusmarket.m02item.service.SubscriptionMatchPort;
import com.campusmarket.m02item.service.SubscriptionNotificationPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m04order.controller.OrderController;
import com.campusmarket.m04order.controller.OrderExceptionHandler;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderConversationPort;
import com.campusmarket.m04order.service.OrderIdentityPort;
import com.campusmarket.m04order.service.OrderItemPort;
import com.campusmarket.m04order.service.OrderLockingService;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import com.campusmarket.m04order.service.OrderNoticePort;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class M02OrderAdaptersTest {
    @Test void itemMappingPreservesNullAndCompleteSnapshotAndDelegatesSold() {
        var b = mock(ItemTradePort.class);
        var adapter = new M02OrderItemAdapter(b);
        when(b.lockById(1L)).thenReturn(null, new ItemTradePort.ItemSnapshot(1L, 2L, "title", new BigDecimal("12.30"), "sold", null),
                new ItemTradePort.ItemSnapshot(1L, 2L, "title", new BigDecimal("12.30"), "on_sale", "/cover.jpg"));
        assertNull(adapter.lockById(1));
        assertNull(adapter.lockById(1).cover());
        assertEquals(new OrderItemPort.LockedItem(1, 2, "on_sale", "title", new BigDecimal("12.30"), "/cover.jpg"), adapter.lockById(1));
        adapter.markSold(1);
        verify(b).markSold(1L);
    }

    @Test void restoreOutcomesAndFailuresAreNotHidden() {
        var b = mock(ItemTradePort.class);
        var adapter = new M02OrderItemAdapter(b);
        var item = new OrderItemPort.LockedItem(1, 2, "sold", "title", BigDecimal.ONE, null);
        for (var outcome : ItemTradePort.RestoreOutcome.values()) {
            when(b.restoreOnSaleIfSold(1L)).thenReturn(outcome);
            assertDoesNotThrow(() -> adapter.restoreOnSaleIfSold(1));
            assertEquals(OrderItemPort.AdminCancellationItemDisposition.valueOf(outcome.name()), adapter.handleAdminCancellation(item));
        }
        when(b.restoreOnSaleIfSold(1L)).thenReturn(null);
        assertThrows(NullPointerException.class, () -> adapter.restoreOnSaleIfSold(1));
        for (var code : List.of(ErrorCode.DEPENDENCY_UNAVAILABLE, ErrorCode.ITEM_STATE_CONFLICT)) {
            var failure = new BizException(code, "failure");
            when(b.restoreOnSaleIfSold(1L)).thenThrow(failure);
            assertSame(failure, assertThrows(BizException.class, () -> adapter.restoreOnSaleIfSold(1)));
            assertSame(failure, assertThrows(BizException.class, () -> adapter.handleAdminCancellation(item)));
            doThrow(failure).when(b).markSold(1L);
            assertSame(failure, assertThrows(BizException.class, () -> adapter.markSold(1)));
            reset(b);
        }
    }

    @Test void incompleteSnapshotBlocksCreationBeforeWritesButNotLocking() {
        var identity = mock(OrderIdentityPort.class);
        var items = mock(OrderItemPort.class);
        var orders = mock(TradeOrderRepository.class);
        var notices = mock(OrderNoticePort.class);
        var conversations = mock(OrderConversationPort.class);
        when(identity.currentUserId()).thenReturn(2L);
        when(items.lockById(1)).thenReturn(new OrderItemPort.LockedItem(1, 3, "on_sale", "title", BigDecimal.ONE, null));
        var service = new OrderApplicationService(identity, items, orders, mock(OrderLockingService.class), notices, conversations, org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        assertThrows(OrderApplicationService.OrderConflictException.class, () -> service.create(
                new CreateOrderRequest(1L, LocalDateTime.now().plusDays(10), "library")));
        verifyNoInteractions(orders, notices, conversations);
    }

    @Test void bExceptionsUseTheirHttpStatusAndCodeOnOrderEndpoints() throws Exception {
        var service = mock(OrderApplicationService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new OrderController(service))
                .setControllerAdvice(new OrderExceptionHandler()).build();
        when(service.cancel(1)).thenThrow(new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "unavailable"));
        mvc.perform(put("/api/v1/orders/1/cancel")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
        doThrow(new BizException(ErrorCode.ITEM_STATE_CONFLICT, "conflict")).when(service).cancel(1);
        mvc.perform(put("/api/v1/orders/1/cancel")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ITEM_STATE_CONFLICT"));
    }

    @Test void pendingTradeCancellationAcceptsBothBOutcomes() {
        for (var outcome : ItemTradePort.RestoreOutcome.values()) {
            var b = mock(ItemTradePort.class);
            when(b.restoreOnSaleIfSold(1L)).thenReturn(outcome);
            var adapter = new M02OrderItemAdapter(b);
            var identity = mock(OrderIdentityPort.class);
            when(identity.currentUserId()).thenReturn(2L);
            var order = new com.campusmarket.m04order.entity.TradeOrder();
            order.setId(4L); order.setItemId(1L); order.setBuyerId(2L); order.setSellerId(3L);
            order.setStatus(com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE);
            var item = new OrderItemPort.LockedItem(1, 3, "sold", "title", BigDecimal.ONE, null);
            var locking = mock(OrderLockingService.class);
            when(locking.lock(4)).thenReturn(new OrderLockingService.LockedOrder(item, order));
            var orders = mock(TradeOrderRepository.class);
            when(orders.cancel(eq(4L), any(), any(), anyString(), any())).thenReturn(true);
            var notices = mock(OrderNoticePort.class);
            var service = new OrderApplicationService(identity, adapter, orders, locking, notices, mock(OrderConversationPort.class), org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
            assertEquals("cancelled", service.cancel(4).status());
            verify(b).restoreOnSaleIfSold(1L);
            verify(notices).sendOrderNotice(any());
        }
    }

    @Test void collaborationDelegatesAndFailsClosedWhenServiceIsMissing() {
        @SuppressWarnings("unchecked") ObjectProvider<OrderModuleCollaborationService> provider = mock(ObjectProvider.class);
        var service = mock(OrderModuleCollaborationService.class);
        when(provider.getObject()).thenReturn(service);
        var adapter = new M02OrderCollaborationAdapter(provider);
        when(service.findPendingTradeItemIds(7)).thenReturn(List.of(1L, 3L));
        when(service.closePendingForOffShelf(8)).thenReturn(2);
        when(service.hasRelatedOrder(8, 9)).thenReturn(true);
        assertEquals(List.of(1L, 3L), adapter.findPendingTradeItemIds(7));
        assertEquals(2, adapter.closePendingForOffShelf(8));
        assertTrue(adapter.hasRelatedOrder(8L, 9L));
        assertFalse(adapter.hasRelatedOrder(8L, 10L));
        assertFalse(adapter.hasRelatedOrder(null, 9L));
        var failure = new IllegalStateException("transaction required");
        when(service.closePendingForOffShelf(8)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> adapter.closePendingForOffShelf(8)));
        when(provider.getObject()).thenThrow(new org.springframework.beans.factory.NoSuchBeanDefinitionException(OrderModuleCollaborationService.class));
        assertThrows(org.springframework.beans.factory.NoSuchBeanDefinitionException.class, () -> adapter.findPendingTradeItemIds(7));
    }

    @Test void relatedOrderQueryUsesBothParticipantsAndValidatesInput() {
        var jdbc = mock(JdbcTemplate.class);
        var repository = new TradeOrderRepository(jdbc);
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq(7L), eq(8L), eq(8L))).thenReturn(true, false);
        var service = new OrderModuleCollaborationService(repository, null, null, null, null);
        assertTrue(service.hasRelatedOrder(7, 8));
        assertFalse(service.hasRelatedOrder(7, 8));
        assertThrows(IllegalArgumentException.class, () -> service.hasRelatedOrder(0, 8));
        verify(jdbc, times(2)).queryForObject(contains("buyer_id = ? OR seller_id = ?"), eq(Boolean.class), eq(7L), eq(8L), eq(8L));
    }

    @Test void completedOrderCursorQueryFiltersAndValidatesWithoutLocking() {
        var jdbc = mock(JdbcTemplate.class);
        var repository = new TradeOrderRepository(jdbc);
        var cutoff = LocalDateTime.of(2026, 12, 14, 12, 0);
        when(jdbc.queryForList(contains("status = ? AND completed_at IS NOT NULL AND completed_at <= ? AND id > ? ORDER BY id ASC LIMIT ?"),
                eq(Long.class), eq("completed"), any(java.sql.Timestamp.class), eq(7L), eq(100)))
                .thenReturn(List.of(8L, 10L));
        assertEquals(List.of(8L, 10L), repository.findCompletedBefore(cutoff, 7, 100));
        verify(jdbc).queryForList(contains("SELECT id FROM trade_order"), eq(Long.class),
                eq("completed"), any(java.sql.Timestamp.class), eq(7L), eq(100));
        for (int invalidLimit : List.of(0, 1001)) {
            assertThrows(IllegalArgumentException.class, () -> repository.findCompletedBefore(cutoff, 7, invalidLimit));
        }
        assertThrows(IllegalArgumentException.class, () -> repository.findCompletedBefore(null, 7, 10));
        assertThrows(IllegalArgumentException.class, () -> repository.findCompletedBefore(cutoff, -1, 10));
    }

    @Test void completedOrderQueryCollaborationDoesNotRequireWritableTransaction() {
        var repository = mock(TradeOrderRepository.class);
        var cutoff = LocalDateTime.of(2026, 12, 14, 12, 0);
        when(repository.findCompletedBefore(cutoff, 0, 20)).thenReturn(List.of(2L, 5L));
        var service = new OrderModuleCollaborationService(repository, null, null, null, null);
        assertEquals(List.of(2L, 5L), service.findCompletedBefore(cutoff, 0, 20));
        verify(repository).findCompletedBefore(cutoff, 0, 20);
    }

    @Test void offShelfCloseRequiresWritableTransactionAndPropagatesNoticeFailure() {
        var orders = mock(TradeOrderRepository.class);
        var notices = mock(OrderNoticePort.class);
        var identity = mock(com.campusmarket.m04order.service.OrderIdentityPort.class);
        var service = new OrderModuleCollaborationService(orders, null, null, notices, identity);
        assertThrows(IllegalStateException.class, () -> service.closePendingForOffShelf(8));
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            org.springframework.transaction.support.TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
            assertThrows(IllegalStateException.class, () -> service.closePendingForOffShelf(8));
            org.springframework.transaction.support.TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
            var order = new com.campusmarket.m04order.entity.TradeOrder();
            order.setId(4L); order.setItemId(8L); order.setBuyerId(2L); order.setSellerId(3L);
            order.setStatus(com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM);
            when(orders.findPendingForItemForUpdate(8)).thenReturn(List.of(order));
            when(orders.cancel(eq(4L), any(), any(), anyString(), any())).thenReturn(true);
            assertEquals(1, service.closePendingForOffShelf(8));
            verify(notices).sendOrderNotices(argThat(commands -> commands.size() == 1
                    && commands.get(0).orderId() == 4 && commands.get(0).recipientId() == 2));
            var failure = new IllegalStateException("notification failure");
            when(notices.sendOrderNotices(anyList())).thenThrow(failure);
            assertSame(failure, assertThrows(IllegalStateException.class, () -> service.closePendingForOffShelf(8)));
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
            org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test void realBServiceAndM04AdaptersAssembleWithoutCycle() {
        var runner = new ApplicationContextRunner().withUserConfiguration(Components.class)
                .withBean(ItemRepository.class, () -> mock(ItemRepository.class))
                .withBean(ItemImageRepository.class, () -> mock(ItemImageRepository.class))
                .withBean(TradeOrderRepository.class, () -> mock(TradeOrderRepository.class))
                .withBean(com.campusmarket.m04order.service.OrderIdentityPort.class,
                        () -> mock(com.campusmarket.m04order.service.OrderIdentityPort.class))
                .withBean(OrderNoticePort.class, () -> mock(OrderNoticePort.class))
                .withBean(SubscriptionMatchPort.class, () -> mock(SubscriptionMatchPort.class))
                .withBean(SubscriptionNotificationPort.class, () -> mock(SubscriptionNotificationPort.class));
        runner.run(context -> {
            assertNull(context.getStartupFailure());
            assertTrue(context.getBeansOfType(OrderItemPort.class).isEmpty());
            assertTrue(context.getBeansOfType(OrderClosePort.class).isEmpty());
            assertTrue(context.getBeansOfType(OrderQueryPort.class).isEmpty());
            assertTrue(context.getBeansOfType(PendingTradeQueryPort.class).isEmpty());
        });
        runner.withPropertyValues("m04.order.enabled=true").run(context -> {
            assertNull(context.getStartupFailure());
            assertEquals(1, context.getBeansOfType(OrderItemPort.class).size());
            assertEquals(1, context.getBeansOfType(OrderClosePort.class).size());
            assertEquals(1, context.getBeansOfType(OrderQueryPort.class).size());
            assertEquals(1, context.getBeansOfType(PendingTradeQueryPort.class).size());
            assertNotNull(context.getBean(OrderModuleCollaborationService.class));
            assertNotNull(context.getBean(ItemService.class));
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({ItemService.class, M02OrderItemAdapter.class, M02OrderCollaborationAdapter.class,
            OrderModuleCollaborationService.class, OrderLockingService.class})
    static class Components {}
}
