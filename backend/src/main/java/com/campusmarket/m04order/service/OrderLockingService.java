package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Shared lock order for M04 writes: locate ID, lock item, then lock and recheck order. */
@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderLockingService {
    private final TradeOrderRepository orders;
    private final OrderItemPort items;

    public OrderLockingService(TradeOrderRepository orders, OrderItemPort items) {
        this.orders = orders;
        this.items = items;
    }

    public LockedOrder lock(long orderId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Order lock requires an active transaction");
        }
        long itemId = orders.findItemIdByOrderId(orderId)
                .orElseThrow(OrderApplicationService.OrderNotFoundException::new);
        OrderItemPort.LockedItem item = items.lockById(itemId);
        if (item == null) {
            throw new OrderApplicationService.OrderConflictException("Order item disappeared");
        }
        TradeOrder order = orders.findByIdForUpdate(orderId)
                .orElseThrow(OrderApplicationService.OrderNotFoundException::new);
        if (!order.getItemId().equals(item.itemId()) || !order.getSellerId().equals(item.sellerId())) {
            throw new OrderApplicationService.OrderConflictException("Order item or seller changed");
        }
        return new LockedOrder(item, order);
    }

    public record LockedOrder(OrderItemPort.LockedItem item, TradeOrder order) {}
}
