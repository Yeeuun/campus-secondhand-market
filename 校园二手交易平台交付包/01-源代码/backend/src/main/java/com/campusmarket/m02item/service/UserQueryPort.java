package com.campusmarket.m02item.service;

/**
 * A（M01 账号）提供给 B 的卖家公开资料契约，用于商品详情展示。
 * 未提供实现时详情页 seller.nickname / avatarUrl 为空，前端回退为“用户 {id}”。
 */
public interface UserQueryPort {

    SellerProfile findSeller(Long userId);

    record SellerProfile(Long userId, String nickname, String avatarUrl) {
    }
}
