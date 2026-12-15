package com.campusmarket.integration.abcd;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import com.campusmarket.m06review.dto.OrderSnapshot;
import com.campusmarket.m06review.service.CompletedOrderQueryPort;
import com.campusmarket.m06review.service.OrderPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.LocalDateTime;

/** C owns item/conversation/collaboration adapters. D only adapts order facts. */
@Configuration
public class OrderAdapters {
    @Bean OrderPort reviewOrders(ObjectProvider<OrderModuleCollaborationService> orders,
                                ObjectProvider<CompletedOrderQueryPort> completedOrders) {
        return new OrderPort() {
            public OrderSnapshot lock(long id) {
                var service=orders.getIfAvailable();
                if (service==null) throw new BusinessException(503,"ORDER_ADAPTER_REQUIRED","请先启用 M04 订单服务");
                var o=service.findOrderFactForUpdate(id).orElseThrow(()->new BusinessException(404,"ORDER_NOT_FOUND","订单不存在"));
                return new OrderSnapshot(o.orderId(),o.itemId(),o.buyerId(),o.sellerId(),o.status().getValue(),o.completedAt());
            }
            public java.util.List<Long> overdueIds(java.time.LocalDateTime cutoff,long after,int limit) {
                var query=completedOrders.getIfAvailable();
                if (query==null) throw new BusinessException(503,"ORDER_SCAN_ADAPTER_REQUIRED","C 尚未提供已完成订单扫描接口，请保持自动好评任务关闭");
                return query.findCompletedBefore(cutoff,after,limit);
            }
        };
    }

    @Bean CompletedOrderQueryPort completedOrders(ObjectProvider<OrderModuleCollaborationService> orders) {
        return (cutoff, afterId, limit) -> {
            var service = orders.getIfAvailable();
            if (service == null) throw new BusinessException(503,"ORDER_ADAPTER_REQUIRED","请先启用 M04 订单服务");
            return service.findCompletedBefore(cutoff,afterId,limit);
        };
    }
}
