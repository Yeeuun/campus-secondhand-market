package com.campusmarket.m02item.service;

/**
 * A（M05 站内消息）提供给 B 的协作契约：商品下架后把相关会话置为只读，原消息保留。
 * 未提供实现时 B 只完成自身状态变更。
 */
public interface ConversationPort {

    void markReadOnlyByItem(Long itemId);
}
