package com.campusmarket.m04order.dto;

import java.time.LocalDateTime;
import java.math.BigDecimal;

public record OrderSummary(long orderId, long itemId, String itemTitleSnapshot, BigDecimal itemPriceSnapshot, String itemCoverSnapshot, long buyerId, long sellerId,
                           String status, LocalDateTime appointTime, String appointPlace,
                           LocalDateTime buyerConfirmedAt, LocalDateTime sellerConfirmedAt,
                           String buyerNickname, String sellerNickname) {}
