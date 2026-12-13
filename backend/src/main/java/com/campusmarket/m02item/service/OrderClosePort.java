package com.campusmarket.m02item.service;

/**
 * C（M04 订单）提供给 B 的协作契约：商品下架时关闭同一商品仍待确认的申请。
 * 未提供实现时 B 只完成自身状态变更。取消来源由 B 固定传 system。
 */
public interface OrderClosePort {

    void closePendingByItem(Long itemId, String cancelBy);
}
