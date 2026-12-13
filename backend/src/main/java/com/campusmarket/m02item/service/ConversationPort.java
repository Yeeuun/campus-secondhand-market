package com.campusmarket.m02item.service;

/**
 * A（M05 站内消息）提供给 B 的协作契约。
 * 未提供实现时 B 只完成自身状态变更，可见性判定降级为「仅卖家/管理员/关联订单用户」。
 */
public interface ConversationPort {

    /** 商品下架或售出后把相关会话置为只读，原消息保留。 */
    void markReadOnlyByItem(Long itemId);

    /**
     * 该用户是否为这件商品会话的参与者（只读查询，不创建会话）。
     * 供 V1.4 FR-P1-05-04 的详情可见性判定使用：
     * 卖家自主下架后原会话参与者可看基础详情，管理员违规下架后不可查看。
     */
    boolean isParticipant(Long itemId, Long userId);
}
