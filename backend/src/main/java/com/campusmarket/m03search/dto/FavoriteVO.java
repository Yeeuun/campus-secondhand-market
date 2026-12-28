package com.campusmarket.m03search.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 收藏列表项，商品部分字段由 M02 的商品查询契约提供。 */
public record FavoriteVO(
        Long itemId,
        String title,
        BigDecimal price,
        String coverUrl,
        String itemStatus,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime favoritedAt) {
}
