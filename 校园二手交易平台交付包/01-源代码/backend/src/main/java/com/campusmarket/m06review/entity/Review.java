package com.campusmarket.m06review.entity;


public record Review(long id, long orderId, long itemId, long fromUserId, long toUserId,
    String level, String content, java.util.List<String> images, boolean isAutoGood, java.time.LocalDateTime createdAt) {}
