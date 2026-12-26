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

    /**
     * 订单取消后释放商品：仅「已售且未被强制下架」恢复到在售（BR-P1-04-02）。
     * 管理员强制下架、审核驳回、卖家账号停用、商品信息不全时保持不可售并返回 KEPT_UNAVAILABLE。
     * 卖家账号状态无法确认时抛 503，由调用方事务回滚后重试，不会静默恢复在售。
     * 本方法只改商品状态，<b>不回调订单关闭与会话服务</b>，避免与调用方的取消流程形成循环调用。
     */
    RestoreOutcome restoreOnSaleIfSold(Long itemId);

    /** 订单取消后释放商品的处置结果。 */
    enum RestoreOutcome {
        /** 商品已处于在售，可继续交易。 */
        RESTORED_ON_SALE,
        /** 保持不可售：管理员下架、审核驳回、账号停用或信息不全，调用方无需再触发下架联动。 */
        KEPT_UNAVAILABLE
    }

    /** 商品是否处于管理员强制下架状态。 */
    boolean isForcedOffShelf(Long itemId);

    /** 交易场景需要的商品信息，字段为 C 的 LockedItem(itemId,sellerId,status) 的超集；coverUrl 供订单快照使用。 */
    record ItemSnapshot(Long itemId, Long sellerId, String title, BigDecimal price, String status, String coverUrl) {
    }
}
