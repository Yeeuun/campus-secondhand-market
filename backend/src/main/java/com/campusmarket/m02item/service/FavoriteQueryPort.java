package com.campusmarket.m02item.service;

/**
 * M03（收藏）提供给 M02 的收藏状态查询契约。
 * 由 FavoriteService 实现；M02 通过 ObjectProvider 可选注入，未实现时详情页 favorited 固定为 false。
 */
public interface FavoriteQueryPort {

    boolean isFavorited(Long userId, Long itemId);
}
