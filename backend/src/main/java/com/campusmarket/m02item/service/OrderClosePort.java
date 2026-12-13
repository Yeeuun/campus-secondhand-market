package com.campusmarket.m02item.service;

/**
 * C（M04 订单）提供给 B 的协作契约：商品下架时关闭同一商品仍待确认的申请。
 * 签名对齐 C 的 OrderModuleCollaborationService.closePendingForOffShelf(long itemId)，
 * 取消来源由 C 固定写 system，返回实际关闭的申请数；未提供实现时 B 只完成自身状态变更。
 */
public interface OrderClosePort {

    int closePendingForOffShelf(long itemId);
}
