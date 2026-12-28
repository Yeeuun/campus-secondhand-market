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
    private final OrderNoticePort notices;
    private final OrderIdentityPort identity;

    public OrderAutoCompletionService(OrderLockingService locking, TradeOrderRepository orders,
                                      OrderNoticePort notices, OrderIdentityPort identity) {
        this.locking = locking;
        this.orders = orders;
        this.notices = notices;
        this.identity = identity;
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public boolean completeIfDue(long orderId, LocalDateTime now) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                && !Integer.valueOf(java.sql.Connection.TRANSACTION_READ_COMMITTED).equals(
                        org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw new IllegalStateException("Automatic completion requires an explicit READ_COMMITTED transaction");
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
        // System completion permits inactive participants, but locks both before notices.
        identity.lockAccountsAndRequireActive(java.util.List.of(order.getBuyerId(), order.getSellerId()), java.util.List.of());
        // Does not write either participant's confirmation timestamp.
        boolean completed = orders.completeDue(orderId, now, cutoff);
        if (completed) {
            OrderNoticeCommand buyer = new OrderNoticeCommand(order.getId(), order.getItemId(),
                    order.getBuyerId(), order.getSellerId(), order.getBuyerId(),
                    OrderNoticeEventType.ORDER_AUTO_COMPLETED);
            OrderNoticeCommand seller = new OrderNoticeCommand(order.getId(), order.getItemId(),
                    order.getBuyerId(), order.getSellerId(), order.getSellerId(),
                    OrderNoticeEventType.ORDER_AUTO_COMPLETED);
            notices.sendOrderNotice(buyer);
            notices.sendOrderNotice(seller);
        }
        return completed;
    }
}
