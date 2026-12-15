package com.campusmarket.m02item.service;

/**
 * C（M04 订单）提供给 B 的关联订单查询契约。
 * 用于 BR-P1-02-02：已售 / 已下架商品的详情仅卖家本人、关联订单用户与管理员可见。
 * 未提供实现时仅卖家本人与管理员可查看。
 */
public interface OrderQueryPort {

    boolean hasRelatedOrder(Long itemId, Long userId);
}
