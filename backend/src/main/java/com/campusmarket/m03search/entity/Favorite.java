package com.campusmarket.m03search.entity;

import java.time.LocalDateTime;

/** favorite 表实体（M03 数据所有权）。 */
public record Favorite(Long id, Long userId, Long itemId, LocalDateTime createdAt) {
}
