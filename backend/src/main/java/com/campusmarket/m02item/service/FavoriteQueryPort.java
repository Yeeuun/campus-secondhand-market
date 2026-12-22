package com.campusmarket.m02item.service;

/**
 * M03（收藏）提供给 M02 的收藏状态查询契约。
 * 由 FavoriteService 实现；M02 通过 ObjectProvider 可选注入，未实现时详情页 favorited 固定为 false。
 */
public interface FavoriteQueryPort {

    boolean isFavorited(Long userId, Long itemId);

    /** 近期收藏的商品 ID，供 M12 猜你喜欢分析偏好；默认空列表保证旧实现兼容。 */
    default java.util.List<Long> findFavoriteItemIds(Long userId) {
        return java.util.List.of();
    }
}
