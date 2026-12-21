package com.campusmarket.integration.m11;

import com.campusmarket.m02item.service.SubscriptionNotificationPort;
import com.campusmarket.m11notification.NotificationService;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * B 发布流程与 A（M11）通知服务之间的适配器。
 *
 * <p>正式通知服务为 {@code com.campusmarket.m11notification.NotificationService}，
 * 批量接口 {@code int notifySubscriptionMatches(long, long, String, List<Long>)}。
 * 正式集成环境必须存在该 Bean，由 Spring 构造器注入保证；调用异常原样向上抛出，
 * 使商品发布事务整体回滚，不静默跳过通知。</p>
 */
@Component
public class M11SubscriptionNotificationAdapter implements SubscriptionNotificationPort {

    private final NotificationService notificationService;

    public M11SubscriptionNotificationAdapter(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Override
    public int notifySubscriptionMatches(long sellerId, long itemId, String itemTitle, List<Long> recipientIds) {
        List<Long> recipients = recipientIds == null ? List.of() : List.copyOf(recipientIds);
        return notificationService.notifySubscriptionMatches(sellerId, itemId, itemTitle, recipients);
    }
}