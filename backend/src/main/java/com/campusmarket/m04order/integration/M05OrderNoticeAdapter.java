package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.service.OrderNoticeCommand;
import com.campusmarket.m04order.service.OrderNoticePort;
import com.campusmarket.m05message.service.OrderNoticeService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Delegates synchronously to M05, which requires the caller's transaction. */
@Component
@ConditionalOnProperty(name = "m04.order.enabled", havingValue = "true")
public class M05OrderNoticeAdapter implements OrderNoticePort {
    private final OrderNoticeService service;

    public M05OrderNoticeAdapter(OrderNoticeService service) { this.service = service; }

    @Override
    public long sendOrderNotice(OrderNoticeCommand command) {
        return service.sendOrderNotice(map(command));
    }

    @Override public java.util.List<Long> sendOrderNotices(java.util.List<OrderNoticeCommand> commands) {
        return service.sendOrderNotices(commands.stream().map(M05OrderNoticeAdapter::map).toList());
    }

    private static com.campusmarket.m05message.service.OrderNoticeCommand map(OrderNoticeCommand command) {
        return new com.campusmarket.m05message.service.OrderNoticeCommand(
                command.orderId(), command.itemId(), command.buyerId(), command.sellerId(),
                command.recipientId(), com.campusmarket.m05message.service.OrderNoticeEventType.valueOf(command.eventType().name()));
    }
}
