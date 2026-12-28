package com.campusmarket.m04order.integration;

import com.campusmarket.m02item.service.ItemTradePort;
import com.campusmarket.m04order.service.OrderItemPort;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** B owns the item row, policy and updates; the caller owns the transaction. */
@Component
@ConditionalOnProperty(name = "m04.order.enabled", havingValue = "true")
public class M02OrderItemAdapter implements OrderItemPort {
    private final ItemTradePort items;

    public M02OrderItemAdapter(ItemTradePort items) { this.items = items; }

    @Override public LockedItem lockById(long itemId) {
        var item = items.lockById(itemId);
        return item == null ? null : new LockedItem(item.itemId(), item.sellerId(), item.status(),
                item.title(), item.price(), item.coverUrl());
    }

    @Override public void markSold(long itemId) { items.markSold(itemId); }

    @Override public void restoreOnSaleIfSold(long itemId) {
        Objects.requireNonNull(items.restoreOnSaleIfSold(itemId), "Item restore outcome is required");
    }

    @Override public AdminCancellationItemDisposition handleAdminCancellation(LockedItem item) {
        return switch (Objects.requireNonNull(items.restoreOnSaleIfSold(item.itemId()), "Item restore outcome is required")) {
            case RESTORED_ON_SALE -> AdminCancellationItemDisposition.RESTORED_ON_SALE;
            case KEPT_UNAVAILABLE -> AdminCancellationItemDisposition.KEPT_UNAVAILABLE;
        };
    }
}
