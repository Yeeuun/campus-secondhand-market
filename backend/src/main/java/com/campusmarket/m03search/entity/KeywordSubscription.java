package com.campusmarket.m03search.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** keyword_subscription 表实体（M03 数据所有权）。 */
public record KeywordSubscription(
        Long id,
        Long userId,
        String keyword,
        Long categoryId,
        BigDecimal maxPrice,
        boolean enabled,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}