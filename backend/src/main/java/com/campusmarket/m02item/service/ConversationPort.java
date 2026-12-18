package com.campusmarket.m02item.service;

/**
 * A（M05 站内消息）提供给 B 的下架回调契约：商品下架或售出后把相关会话置为只读，原消息保留。
 * 未提供实现时 B 只完成自身状态变更。
 * 会话访问查询见 {@link ConversationAccessPort}，两者职责分开。
 */
public interface ConversationPort {

    void markReadOnlyByItem(Long itemId);
}
