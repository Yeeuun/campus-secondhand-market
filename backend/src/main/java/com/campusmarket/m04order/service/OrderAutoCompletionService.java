package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A separate Spring bean ensures the scheduler calls the transactional proxy. */
@Service
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderAutoCompletionService {
    private final OrderLockingService locking;
    private final TradeOrderRepository orders;

    public OrderAutoCompletionService(OrderLockingService locking, TradeOrderRepository orders) {
        this.locking = locking;
        this.orders = orders;
    }

    @Transactional
    public boolean completeIfDue(long orderId, LocalDateTime now) {
        if (now == null) {
            throw new IllegalArgumentException("Current time is required");
        }
        OrderLockingService.LockedOrder locked = locking.lock(orderId);
        TradeOrder order = locked.order();
        LocalDateTime cutoff = now.minusHours(72);
        if (order.getStatus() != OrderStatus.PENDING_TRADE
                || order.getAppointTime().isAfter(cutoff)) {
            return false;
        }
        OrderStateRules.complete(order.getStatus());
        // Does not write either participant's confirmation timestamp.
        return orders.completeDue(orderId, now, cutoff);
    }
}
