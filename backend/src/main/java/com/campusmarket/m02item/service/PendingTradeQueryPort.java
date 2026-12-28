package com.campusmarket.m02item.service;

import java.util.List;

/**
 * C（M04 订单）提供给 B 的待交易商品查询契约。
 * 用于卖家封禁时识别「待交易中的已售商品」，与在售商品一并下架（V1.4 4.4.4）。
 * 只读查询，B 不直接访问 trade_order 表；未提供实现时只下架在售商品，
 * 不会误伤已完成交易的已售商品。
 */
public interface PendingTradeQueryPort {

    /** 该卖家 pending_trade 订单对应的去重商品 ID。 */
    List<Long> findPendingTradeItemIds(long sellerId);
}
