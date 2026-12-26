package com.campusmarket.m04order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderDetail(long orderId, long itemId, String itemTitleSnapshot, BigDecimal itemPriceSnapshot,
                          String itemCoverSnapshot, long buyerId, long sellerId, String status,
                          LocalDateTime appointTime, String appointPlace, LocalDateTime createdAt,
                          LocalDateTime agreedAt, LocalDateTime buyerConfirmedAt, LocalDateTime sellerConfirmedAt,
                          LocalDateTime completedAt, String cancelBy, String cancelReason,
                          LocalDateTime cancelledAt, LocalDateTime updatedAt,
                          String buyerNickname, String sellerNickname) {}
