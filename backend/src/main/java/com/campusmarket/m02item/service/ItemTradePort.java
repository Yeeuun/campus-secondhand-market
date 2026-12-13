package com.campusmarket.m02item.service;

import java.math.BigDecimal;

/**
 * M02 提供给 C（M04 订单）的交易协作契约。
 * 由 ItemService 实现；调用方必须已开启事务，保证商品与订单同事务，且先锁商品行。
 */
public interface ItemTradePort {

    /** SELECT ... FOR UPDATE；商品不存在抛 404，非在售抛 409 ITEM_STATE_CONFLICT。 */
    ItemSnapshot lockForTrade(Long itemId);

    /** 卖家同意交易：在售 → 已售。 */
    void markSold(Long itemId);

    /** 订单取消后释放商品：已售 → 在售；管理员强制下架的商品保持下架（BR-P1-04-02）。 */
    void restoreOnSale(Long itemId);

    /** 商品是否处于管理员强制下架状态。 */
    boolean isForcedOffShelf(Long itemId);

    /** 交易场景需要的最小商品信息。 */
    record ItemSnapshot(Long itemId, Long sellerId, String title, BigDecimal price, String status) {
    }
}
