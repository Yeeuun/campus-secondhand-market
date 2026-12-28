package com.campusmarket.m07report.entity;


public record Report(long id, long reporterId, String targetType, long targetId, Long orderId,
    String reason, String description, String status, String resolution,
    java.time.LocalDateTime createdAt, java.time.LocalDateTime updatedAt) {}
