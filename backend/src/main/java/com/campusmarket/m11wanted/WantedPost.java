package com.campusmarket.m11wanted;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** wanted_post 表实体（V014），用户侧求购帖由 M11 求购模块维护。 */
public record WantedPost(
        Long id,
        Long buyerId,
        Long categoryId,
        String title,
        BigDecimal maxPrice,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static final String STATUS_OPEN = "open";
    public static final String STATUS_CLOSED = "closed";
    public static final String STATUS_OFF_SHELF = "off_shelf";
}