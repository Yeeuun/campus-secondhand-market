package com.campusmarket.m05message.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Public A-to-C boundary. Caller must validate order facts and use the shared transaction. */
@Service
public class OrderNoticeService {
    private final OrderNotificationService notifications;
    public OrderNoticeService(OrderNotificationService notifications) { this.notifications = notifications; }

    /** Returns the conversation ID. Requires the caller's order transaction to be active. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long sendOrderNotice(OrderNoticeCommand command) {
        validate(command);
        String eventKey = eventKey(command);
        return notifications.notifyOrderEvent(new OrderNotificationService.OrderNotice(
                command.itemId(), command.buyerId(), command.sellerId(), command.recipientId(),
                eventKey, content(command.eventType())));
    }

    /** Caller has prelocked all item, order and user rows in one writable transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> sendOrderNotices(List<OrderNoticeCommand> commands) {
        if (commands == null || commands.isEmpty())
            throw new IllegalArgumentException("Order notices are required");
        List<OrderNotificationService.OrderNotice> batch = new ArrayList<>(commands.size());
        for (OrderNoticeCommand command : commands) {
            if (command == null) throw new IllegalArgumentException("Invalid order notice command");
            validate(command);
            batch.add(new OrderNotificationService.OrderNotice(command.itemId(), command.buyerId(),
                    command.sellerId(), command.recipientId(), eventKey(command), content(command.eventType())));
        }
        return notifications.notifyOrderEvents(batch);
    }

    private static void validate(OrderNoticeCommand command) {
        Objects.requireNonNull(command, "command");
        if (command.orderId() <= 0 || command.itemId() <= 0 || command.buyerId() <= 0
                || command.sellerId() <= 0 || command.buyerId() == command.sellerId()
                || (command.recipientId() != command.buyerId() && command.recipientId() != command.sellerId())
                || command.eventType() == null) {
            throw new IllegalArgumentException("Invalid order notice command");
        }
    }

    /** Stable key assumes at most one effective occurrence of each type per order and recipient. */
    static String eventKey(OrderNoticeCommand command) {
        return "order:" + command.orderId() + ":" + command.eventType().name() + ":" + command.recipientId();
    }

    public static String content(OrderNoticeEventType event) {
        return switch (event) {
            case ORDER_CREATED -> "订单已创建，请查看订单详情。";
            case ORDER_ACCEPTED -> "订单已被接受，请查看订单详情。";
            case ORDER_REJECTED -> "订单未被接受，请查看订单详情。";
            case BUYER_CANCELLED -> "买家已取消订单。";
            case SELLER_CANCELLED -> "卖家已取消订单。";
            case OTHER_REQUEST_CLOSED -> "该商品的其他购买申请已关闭。";
            case ITEM_OFF_SHELF_CLOSED -> "商品已下架，相关订单已关闭。";
            case ORDER_PARTY_CONFIRMED -> "对方已确认交易完成，请确认你的交易状态。";
            case ORDER_COMPLETED -> "订单已完成。";
            case ORDER_AUTO_COMPLETED -> "订单已自动完成。";
            case ADMIN_CANCELLED -> "订单已由管理员取消。";
            case ACCOUNT_BANNED_CANCELLED -> "因账号状态变化，相关订单已取消。";
        };
    }
}
