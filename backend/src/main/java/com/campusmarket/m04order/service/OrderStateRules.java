package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.OrderStatus;
import java.util.Objects;

/**
 * Validates only the order status edge for each operation. Callers must separately
 * check identity, item state, appointment time, confirmations and transaction safety.
 */
public final class OrderStateRules {
    private OrderStateRules() {
    }

    public static OrderStatus accept(OrderStatus current) {
        return require(current, OrderStatus.PENDING_CONFIRM, OrderStatus.PENDING_TRADE, "accept");
    }

    public static OrderStatus reject(OrderStatus current) {
        return require(current, OrderStatus.PENDING_CONFIRM, OrderStatus.REJECTED, "reject");
    }

    /** Buyer, seller or authorized administrator may cancel before completion. */
    public static OrderStatus cancel(OrderStatus current) {
        Objects.requireNonNull(current, "current status");
        if (current == OrderStatus.PENDING_CONFIRM || current == OrderStatus.PENDING_TRADE) {
            return OrderStatus.CANCELLED;
        }
        throw invalid(current, "cancel");
    }

    /** Call only when both confirmations exist or the 72-hour completion is due. */
    public static OrderStatus complete(OrderStatus current) {
        return require(current, OrderStatus.PENDING_TRADE, OrderStatus.COMPLETED, "complete");
    }

    /** Close another pending request after acceptance or item withdrawal. */
    public static OrderStatus systemClosePending(OrderStatus current) {
        return require(current, OrderStatus.PENDING_CONFIRM, OrderStatus.CANCELLED, "system close");
    }

    private static OrderStatus require(OrderStatus current, OrderStatus expected,
                                       OrderStatus next, String operation) {
        Objects.requireNonNull(current, "current status");
        if (current != expected) {
            throw invalid(current, operation);
        }
        return next;
    }

    private static IllegalStateException invalid(OrderStatus current, String operation) {
        return new IllegalStateException("Cannot " + operation + " order in status " + current.getValue());
    }
}
