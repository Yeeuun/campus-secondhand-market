package com.campusmarket.m08admin.service;

import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderAdminService {
    private final AdminActorResolver actors;
    private final ObjectProvider<OrderModuleCollaborationService> orders;
    private final AuditLogRepository audit;

    public OrderAdminService(AdminActorResolver actors, ObjectProvider<OrderModuleCollaborationService> orders,
                             AuditLogRepository audit) {
        this.actors = actors;
        this.orders = orders;
        this.audit = audit;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderDecisionResponse cancel(long orderId, String reason) {
        long actorId = actors.requireAdminId();
        if (orderId < 1 || reason == null || reason.trim().isEmpty() || reason.trim().length() > 200) {
            throw new IllegalArgumentException("取消理由去除首尾空白后须为 1–200 字符，订单 ID 须为正数");
        }
        var service = orders.getIfAvailable();
        if (service == null) {
            throw new AdminApiException(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "订单服务尚未启用");
        }
        String normalizedReason = reason.trim();
        var result = service.cancelByAdmin(orderId, normalizedReason);
        audit.append(actorId, "order", orderId, "ORDER_CANCELLED", normalizedReason);
        return result;
    }
}
