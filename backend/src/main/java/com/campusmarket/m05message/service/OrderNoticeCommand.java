package com.campusmarket.m05message.service;

/** Trusted command created by an order-domain service after validating the order. */
public record OrderNoticeCommand(long orderId, long itemId, long buyerId, long sellerId,
                                 long recipientId, OrderNoticeEventType eventType) {}
