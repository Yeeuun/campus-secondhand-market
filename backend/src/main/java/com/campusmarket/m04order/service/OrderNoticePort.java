package com.campusmarket.m04order.service;

/** Synchronous adapter boundary. Implementations must join the active order transaction. */
public interface OrderNoticePort {
    long sendOrderNotice(OrderNoticeCommand command);
}
