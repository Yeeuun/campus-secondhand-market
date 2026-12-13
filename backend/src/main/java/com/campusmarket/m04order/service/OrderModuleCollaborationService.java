package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** M04-owned facts and internal operations for B/D/E; no public HTTP or external-table writes. */
@Service
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderModuleCollaborationService {
    private final TradeOrderRepository orders;
    private final OrderLockingService locking;
    private final OrderItemPort items;

    public OrderModuleCollaborationService(TradeOrderRepository orders, OrderLockingService locking,
                                          OrderItemPort items) {
        this.orders = orders;
        this.locking = locking;
        this.items = items;
    }

    /**
     * B owns the transaction and must lock the item row first, then mark it off_shelf
     * and call this method before committing. Uses B's same DataSource/transaction.
     * This method does not call B, preventing a circular service call.
     */
    public int closePendingForOffShelf(long itemId) {
        if (itemId < 1) {
            throw new IllegalArgumentException("itemId must be positive");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("B must call within a writable item-lock transaction");
        }
        return orders.closePendingForItem(itemId, "商品已下架", OrderBusinessClock.now());
    }

    /**
     * Internal E-module capability only. The caller must authorize the administrator and retain
     * its own audit identity; no user-facing M04 REST endpoint is exposed for this operation.
     */
    @Transactional
    public OrderDecisionResponse cancelByAdmin(long orderId, String reason) {
        if (orderId < 1) throw new IllegalArgumentException("orderId must be positive");
        if (reason == null || reason.isBlank() || reason.trim().length() > 200) {
            throw new IllegalArgumentException("Cancellation reason must contain 1..200 characters");
        }
        String normalizedReason = reason.trim();
        OrderLockingService.LockedOrder locked = locking.lock(orderId);
        TradeOrder order = locked.order();
        try {
            OrderStateRules.cancel(order.getStatus());
        } catch (IllegalStateException exception) {
            throw new OrderApplicationService.OrderConflictException(exception.getMessage());
        }

        if (order.getStatus() == OrderStatus.PENDING_TRADE) {
            if ("sold".equals(locked.item().status())) {
                OrderItemPort.AdminCancellationItemDisposition disposition =
                        items.handleAdminCancellation(locked.item());
                if (disposition == null) throw new IllegalStateException("Admin item disposition is required");
            } else if (!"off_shelf".equals(locked.item().status())) {
                throw new OrderApplicationService.OrderConflictException("Item state does not match pending trade");
            }
        }

        if (!orders.cancel(orderId, order.getStatus(), CancelBy.ADMIN, normalizedReason,
                OrderBusinessClock.now())) {
            throw new OrderApplicationService.OrderConflictException("Order status changed");
        }
        return new OrderDecisionResponse(orderId, OrderStatus.CANCELLED.getValue());
    }

    /** Order facts only; D owns review eligibility and the seven-day evaluation rule. */
    public Optional<OrderFact> findOrderFact(long orderId) {
        if (orderId < 1) {
            throw new IllegalArgumentException("orderId must be positive");
        }
        return orders.findById(orderId).map(OrderModuleCollaborationService::fact);
    }

    private static OrderFact fact(TradeOrder order) {
        return new OrderFact(order.getId(), order.getStatus(), order.getBuyerId(),
                order.getSellerId(), order.getCompletedAt());
    }

    public record OrderFact(long orderId, OrderStatus status, long buyerId,
                            long sellerId, LocalDateTime completedAt) {}
}
