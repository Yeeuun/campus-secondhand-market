package com.campusmarket.m04order.dto;

import java.time.LocalDateTime;

public record OrderSummary(long orderId, long itemId, long buyerId, long sellerId,
                           String status, LocalDateTime appointTime, String appointPlace,
                           LocalDateTime buyerConfirmedAt, LocalDateTime sellerConfirmedAt) {}
