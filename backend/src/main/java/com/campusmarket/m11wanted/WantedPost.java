package com.campusmarket.m11wanted;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** wanted_post 表实体（V014），用户侧求购帖由 M11 求购模块维护。 */
public record WantedPost(
        Long id,
        Long buyerId,
        Long categoryId,
        Integer conditionExpectation,
        String title,
        BigDecimal maxPrice,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static final String STATUS_OPEN = "open";
    public static final String STATUS_CLOSED = "closed";
    public static final String STATUS_OFF_SHELF = "off_shelf";

    /** 兼容旧调用：未填写成色期望时按不限成色（null）处理。 */
    public WantedPost(Long id, Long buyerId, Long categoryId, String title, BigDecimal maxPrice,
                      String description, String status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, buyerId, categoryId, null, title, maxPrice, description, status, createdAt, updatedAt);
    }
}