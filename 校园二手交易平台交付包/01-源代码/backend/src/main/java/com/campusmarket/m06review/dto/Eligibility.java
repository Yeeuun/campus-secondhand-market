package com.campusmarket.m06review.dto;


public record Eligibility(long orderId, boolean canReview, String reason, java.time.LocalDateTime deadline,
    com.campusmarket.m06review.entity.Review review) {}
