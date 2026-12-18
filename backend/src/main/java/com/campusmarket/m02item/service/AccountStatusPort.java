package com.campusmarket.m02item.service;

/**
 * A（M01 账号）提供给 B 的账号状态查询契约。
 * 用于订单取消后恢复在售前的校验：卖家账号已停用时不再把商品恢复为在售（V1.4 4.4.4）。
 * 未提供实现时按「账号有效」处理，不阻断既有流程。
 */
public interface AccountStatusPort {

    /** 账号是否可用（未封禁、未注销）。 */
    boolean isActive(Long userId);
}
