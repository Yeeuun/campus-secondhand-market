package com.campusmarket.m03search.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 关键词订阅展示对象。 */
public record SubscriptionVO(
        Long id,
        String keyword,
        Long categoryId,
        BigDecimal maxPrice,
        boolean enabled,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime updatedAt) {
}