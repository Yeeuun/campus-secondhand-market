package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.List;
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
    private final OrderNoticePort notices;

    public OrderModuleCollaborationService(TradeOrderRepository orders, OrderLockingService locking,
                                          OrderItemPort items, OrderNoticePort notices) {
        this.orders = orders;
        this.locking = locking;
        this.items = items;
        this.notices = notices;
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
        var closed = orders.closePendingForItem(itemId, "商品已下架", OrderBusinessClock.now());
        closed.forEach(order -> send(order, order.getBuyerId(), OrderNoticeEventType.ITEM_OFF_SHELF_CLOSED));
        return closed.size();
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
        sendBoth(order, OrderNoticeEventType.ADMIN_CANCELLED);
        return new OrderDecisionResponse(orderId, OrderStatus.CANCELLED.getValue());
    }

    /** Order facts only; D owns review eligibility and the seven-day evaluation rule. */
    public Optional<OrderFact> findOrderFact(long orderId) {
        if (orderId < 1) {
            throw new IllegalArgumentException("orderId must be positive");
        }
        return orders.findById(orderId).map(OrderModuleCollaborationService::fact);
    }

    /** Read-only completed-order scan for D; candidates are revalidated by D before mutation. */
    @Transactional(readOnly = true)
    public List<Long> findCompletedBefore(LocalDateTime cutoff, long afterId, int limit) {
        return orders.findCompletedBefore(cutoff, afterId, limit);
    }

    /**
     * Locks the order row until the caller's existing writable transaction ends. The caller
     * must use the same DataSource and transaction manager as M04; this method only reads facts.
     * Callers must not acquire an item lock after this order lock.
     */
    public Optional<OrderFact> findOrderFactForUpdate(long orderId) {
        if (orderId < 1) {
            throw new IllegalArgumentException("orderId must be positive");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("Caller must provide a writable transaction");
        }
        return orders.findByIdForUpdate(orderId).map(OrderModuleCollaborationService::fact);
    }

    /** Candidate item IDs only; no final-disposition locks or guarantee that states remain unchanged. */
    public List<Long> findPendingTradeItemIds(long sellerId) {
        if (sellerId < 1) {
            throw new IllegalArgumentException("sellerId must be positive");
        }
        return orders.findPendingTradeItemIds(sellerId);
    }

    /** Boolean participation fact only; B decides item visibility. */
    public boolean hasRelatedOrder(long itemId, long userId) {
        if (itemId < 1 || userId < 1) throw new IllegalArgumentException("IDs must be positive");
        return orders.hasRelatedOrder(itemId, userId);
    }

    private static OrderFact fact(TradeOrder order) {
        return new OrderFact(order.getId(), order.getItemId(), order.getStatus(), order.getBuyerId(),
                order.getSellerId(), order.getCompletedAt());
    }

    private void send(TradeOrder order, long recipientId, OrderNoticeEventType event) {
        notices.sendOrderNotice(new OrderNoticeCommand(order.getId(), order.getItemId(), order.getBuyerId(),
                order.getSellerId(), recipientId, event));
    }

    private void sendBoth(TradeOrder order, OrderNoticeEventType event) {
        send(order, order.getBuyerId(), event);
        send(order, order.getSellerId(), event);
    }

    public record OrderFact(long orderId, long itemId, OrderStatus status, long buyerId,
                            long sellerId, LocalDateTime completedAt) {}
}
