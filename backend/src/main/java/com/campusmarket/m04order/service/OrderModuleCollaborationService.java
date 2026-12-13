package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** M04-owned facts and internal operations for B/D; no HTTP or external-table writes. */
@Service
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderModuleCollaborationService {
    private final TradeOrderRepository orders;

    public OrderModuleCollaborationService(TradeOrderRepository orders) {
        this.orders = orders;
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
        return orders.closePendingForItem(itemId);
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
