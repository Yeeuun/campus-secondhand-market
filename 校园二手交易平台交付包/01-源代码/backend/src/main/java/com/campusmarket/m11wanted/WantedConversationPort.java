package com.campusmarket.m11wanted;

/** M11 求购联系买家时发起 M05 站内会话的跨模块端口。 */
public interface WantedConversationPort {

    /** 创建或复用当前登录卖家与求购发布人的会话，返回会话 ID。 */
    long contactBuyer(long wantedPostId, long buyerId, String wantedTitle);
}