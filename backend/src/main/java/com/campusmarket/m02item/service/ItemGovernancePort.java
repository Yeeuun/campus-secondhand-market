package com.campusmarket.m02item.service;

import java.util.Collection;
import java.util.List;

/**
 * M02 提供给 E（M08 管理员）的处置协作契约：强制下架、封禁用户时批量下架。
 * 审计日志由 E 在同一业务中写入，M02 不重复记录。
 */
public interface ItemGovernancePort {

    void forceOffShelf(Long itemId, Long adminId, String reason);

    /** 批量下架某卖家的全部在售商品，返回实际下架件数。 */
    int forceOffShelfBySeller(Long sellerId, Long adminId, String reason);

    // ---------------- 封禁联合处置（由 E 统一编排） ----------------

    /**
     * 处置候选范围：在售商品与待交易商品，只读不加锁，仅作范围提示。
     * 待交易部分在正式集成模式下缺失或异常会抛 503，避免处置范围不完整。
     */
    DisposalCandidates findDisposalCandidates(Long sellerId);

    /**
     * 按商品 ID 升序逐条加锁，返回锁内最新商品事实供调用方复核。
     * 必须由调用方的可写事务驱动：行锁保留到该事务结束。
     */
    List<LockedItemDetail> lockByIdsAscending(Collection<Long> itemIds);

    /**
     * 已持锁前提下的静默处置：只把商品置为管理员下架，不回调订单与会话、不发通知。
     * 已完成交易的已售商品不会被下架，跳过原因通过返回值反馈。
     * 审核状态保持不变：封禁不是审核结论，不应写入审核驳回。
     * 调用顺序要求：必须在本批订单被取消之前调用。已售商品是否仍属处置范围依赖
     * 订单侧的待交易查询，订单一旦取消就无法再区分「待交易」与「已完成」。
     */
    List<DisposalResult> offShelfBatchSilently(Collection<Long> itemIds, String reason);

    /** 候选范围：在售商品与仍处于待交易范围的已售商品。 */
    record DisposalCandidates(List<Long> onSaleItemIds, List<Long> pendingTradeItemIds) {}

    /** 预锁后的锁内事实。 */
    record LockedItemDetail(Long itemId, Long sellerId, String status,
                            String auditStatus, String offShelfSource) {}

    /** 静默处置结果；未处置时给出跳过原因，便于 E 写审计。 */
    record DisposalResult(Long itemId, boolean disposed, String skippedReason) {}
}
