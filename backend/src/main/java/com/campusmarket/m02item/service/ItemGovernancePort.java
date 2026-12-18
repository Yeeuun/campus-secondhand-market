package com.campusmarket.m02item.service;

/**
 * M02 提供给 E（M08 管理员）的处置协作契约：强制下架、封禁用户时批量下架。
 * 审计日志由 E 在同一业务中写入，M02 不重复记录。
 */
public interface ItemGovernancePort {

    void forceOffShelf(Long itemId, Long adminId, String reason);

    /** 批量下架某卖家的全部在售商品，返回实际下架件数。 */
    int forceOffShelfBySeller(Long sellerId, Long adminId, String reason);
}
