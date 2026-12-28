package com.campusmarket.m03search.dto;

import jakarta.validation.constraints.NotNull;

/** 收藏入参。 */
public record FavoriteRequest(@NotNull(message = "itemId 不能为空") Long itemId) {
}
