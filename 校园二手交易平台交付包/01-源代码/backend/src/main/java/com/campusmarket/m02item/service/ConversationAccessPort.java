package com.campusmarket.m02item.service;

/**
 * A（M05 站内消息）提供给 B 的会话访问查询契约，与负责下架回调的 {@link ConversationPort} 分开。
 * 只读：不创建会话。未提供实现时，B 的详情可见性降级为「仅卖家 / 管理员 / 关联订单用户」。
 */
public interface ConversationAccessPort {

    /**
     * 该用户是否为这件商品会话的参与者。
     * 用于 V1.4 FR-P1-05-01 / FR-P1-05-04：
     * 已售商品的会话参与者可查看详情；卖家自主下架后原会话参与者可看基础详情；管理员违规下架后禁止查看。
     */
    boolean hasConversationForItem(Long itemId, Long userId);
}
