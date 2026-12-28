package com.campusmarket.m04order.integration;

import com.campusmarket.m02item.service.OrderClosePort;
import com.campusmarket.m02item.service.OrderQueryPort;
import com.campusmarket.m02item.service.PendingTradeQueryPort;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Lazy M04 lookup avoids constructing B and M04 in a dependency cycle. */
@Component
@ConditionalOnProperty(name = "m04.order.enabled", havingValue = "true")
public class M02OrderCollaborationAdapter implements OrderClosePort, OrderQueryPort, PendingTradeQueryPort {
    private final ObjectProvider<OrderModuleCollaborationService> orders;
    public M02OrderCollaborationAdapter(ObjectProvider<OrderModuleCollaborationService> orders) { this.orders = orders; }
    @Override public int closePendingForOffShelf(long itemId) { return orders.getObject().closePendingForOffShelf(itemId); }
    @Override public List<Long> findPendingTradeItemIds(long sellerId) { return orders.getObject().findPendingTradeItemIds(sellerId); }
    @Override public boolean hasRelatedOrder(Long itemId, Long userId) {
        if (itemId == null || userId == null || itemId < 1 || userId < 1) return false;
        return orders.getObject().hasRelatedOrder(itemId, userId);
    }
}
