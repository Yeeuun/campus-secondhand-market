package com.campusmarket.m02item.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * D（M06 评价）提供给 B 的商品已买评价契约，用于商品详情组装。
 * 未提供实现时详情页 reviewsAvailable = false，前端提示“评价服务暂不可用”。
 */
public interface ReviewQueryPort {

    List<ReviewView> listByItem(Long itemId, int limit);

    record ReviewView(
            String reviewerNickname,
            String level,
            String content,
            LocalDateTime createdAt,
            Boolean autoDefault,
            List<String> images) {
        public ReviewView { images = images == null ? List.of() : List.copyOf(images); }
    }
}
