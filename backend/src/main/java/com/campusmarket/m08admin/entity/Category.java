package com.campusmarket.m08admin.entity;

import java.time.LocalDateTime;

public record Category(
        Long id,
        Long parentId,
        String name,
        int level,
        int sortOrder,
        boolean enabled,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
