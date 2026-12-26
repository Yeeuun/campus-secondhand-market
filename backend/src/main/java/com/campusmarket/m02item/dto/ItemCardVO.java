package com.campusmarket.m02item.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 列表 / 收藏 / 个人主页共用的商品卡片。 */
public record ItemCardVO(
        Long id,
        String title,
        BigDecimal price,
        /** 成色码 1~4 */
        Integer condition,
        String coverUrl,
        String status,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt) {
}
