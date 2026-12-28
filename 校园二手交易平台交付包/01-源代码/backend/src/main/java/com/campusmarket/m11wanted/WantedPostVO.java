package com.campusmarket.m11wanted;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 用户侧求购帖展示对象；status 为 open / closed / off_shelf。 */
public record WantedPostVO(
        Long id,
        Long buyerId,
        Long categoryId,
        String categoryName,
        Integer conditionExpectation,
        String title,
        BigDecimal maxPrice,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}