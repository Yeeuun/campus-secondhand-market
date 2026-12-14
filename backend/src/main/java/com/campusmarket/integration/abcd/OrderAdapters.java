package com.campusmarket.integration.abcd;

import com.campusmarket.common.BusinessException;
import com.campusmarket.m02item.service.*;
import com.campusmarket.m04order.service.*;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import com.campusmarket.m06review.dto.OrderSnapshot;
import com.campusmarket.m06review.service.OrderPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name="m04.order.enabled",havingValue="true")
public class OrderAdapters {
    @Bean OrderItemPort orderItems(ItemTradePort items, ItemQueryPort query) {
        return new OrderItemPort() {
            public LockedItem lockById(long id) {
                var item=items.lockById(id);
                if(item==null) return null;
                var card=query.findCardsByIds(java.util.List.of(id)).get(id);
                return new LockedItem(id,item.sellerId(),item.status(),item.title(),item.price(),card==null?null:card.coverUrl());
            }
            public void markSold(long id) { items.markSold(id); }
            public void restoreOnSaleIfSold(long id) { items.restoreOnSaleIfSold(id); }
            // E's administrative cancellation policy remains fail-closed until its contract is agreed.
        };
    }
    @Bean OrderConversationPort orderConversations(ConversationEligibilityService conversations) {
        return conversations::hasPriorConversation;
    }
    @Bean OrderClosePort closeOrders(OrderModuleCollaborationService orders) { return orders::closePendingForOffShelf; }
    @Bean OrderQueryPort relatedOrders(OrderModuleCollaborationService orders) { return orders::hasRelatedOrder; }
    @Bean OrderPort reviewOrders(OrderModuleCollaborationService orders) {
        return new OrderPort() {
            public OrderSnapshot lock(long id) {
                var o=orders.findOrderFactForUpdate(id).orElseThrow(()->new BusinessException(404,"ORDER_NOT_FOUND","订单不存在"));
                return new OrderSnapshot(o.orderId(),o.itemId(),o.buyerId(),o.sellerId(),o.status().getValue(),o.completedAt());
            }
            public java.util.List<Long> overdueIds(java.time.LocalDateTime cutoff,long after,int limit) {
                return orders.findCompletedBefore(cutoff,after,limit);
            }
        };
    }
}
