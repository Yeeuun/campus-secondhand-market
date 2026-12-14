package com.campusmarket.m02item.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * item 表实体（M02 数据所有权）。
 * 字段与 database/migrations/V001__m02_m03_item.sql 保持一致。
 */
public record Item(
        Long id,
        Long sellerId,
        Long categoryId,
        String title,
        BigDecimal price,
        Integer condition,
        String description,
        String status,
        String auditStatus,
        String offShelfSource,
        String rejectReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
