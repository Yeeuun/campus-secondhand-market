package com.campusmarket.m02item.service;

import java.math.BigDecimal;

/**
 * M02 提供给 C（M04 订单）的交易协作契约。
 * 由 ItemService 实现；调用方必须已开启事务，保证商品与订单同事务，且先锁商品行。
 * 命名与语义对齐 C 在 ymz 分支公布的 com.campusmarket.m04order.service.OrderItemPort：
 * lockById / markSold / restoreOnSaleIfSold；合并时用一个适配器即可对接，或待 C 合入 main 后直接 implements。
 */
public interface ItemTradePort {

    /**
     * SELECT ... FOR UPDATE；商品不存在返回 null（由 C 决定报 404）。
     * 这里只负责加锁并返回当前状态，在售复核由 C 在同一事务内完成。
     */
    ItemSnapshot lockById(Long itemId);

    /** 卖家同意交易：在售 → 已售；未更新到行时抛 409。 */
    void markSold(Long itemId);

    /** 订单取消后释放商品：仅已售 → 在售；管理员强制下架的商品保持下架（BR-P1-04-02）。 */
    void restoreOnSaleIfSold(Long itemId);

    /** 商品是否处于管理员强制下架状态。 */
    boolean isForcedOffShelf(Long itemId);

    /** 交易场景需要的商品信息，字段为 C 的 LockedItem(itemId,sellerId,status) 的超集；coverUrl 供订单快照使用。 */
    record ItemSnapshot(Long itemId, Long sellerId, String title, BigDecimal price, String status, String coverUrl) {
    }
}
