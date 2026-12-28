package com.campusmarket.m04order.service;

/** Trusted notice facts, created only after an order transition succeeds. */
public record OrderNoticeCommand(long orderId, long itemId, long buyerId, long sellerId,
                                 long recipientId, OrderNoticeEventType eventType) {}
