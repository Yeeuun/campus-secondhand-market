package com.campusmarket.m02item.dto;

import java.util.List;
import java.util.Set;

/**
 * 商品三态、审核态、下架来源与成色码，跨模块共享的状态常量。
 * 取值与 docs/INTEGRATION.md §6 及 SRS V1.0 §5.2 一致。
 */
public final class ItemStatus {

    /** 商品状态：在售 */
    public static final String ON_SALE = "on_sale";
    /** 商品状态：已售 */
    public static final String SOLD = "sold";
    /** 商品状态：已下架 */
    public static final String OFF_SHELF = "off_shelf";

    /** 审核状态：待审核 */
    public static final String AUDIT_PENDING = "pending";
    /** 审核状态：审核通过 */
    public static final String AUDIT_APPROVED = "approved";
    /** 审核状态：审核驳回 */
    public static final String AUDIT_REJECTED = "rejected";

    /** 下架来源：卖家自主下架 */
    public static final String SOURCE_SELLER = "seller";
    /** 下架来源：管理员强制下架 */
    public static final String SOURCE_ADMIN = "admin";

    /** 成色码 1~4：1 全新、2 几乎全新、3 轻微使用痕迹、4 明显使用痕迹 */
    public static final Set<Integer> CONDITIONS = Set.of(1, 2, 3, 4);

    /** 合法的商品状态，供参数校验复用 */
    public static final List<String> STATUSES = List.of(ON_SALE, SOLD, OFF_SHELF);

    private ItemStatus() {
    }
}
