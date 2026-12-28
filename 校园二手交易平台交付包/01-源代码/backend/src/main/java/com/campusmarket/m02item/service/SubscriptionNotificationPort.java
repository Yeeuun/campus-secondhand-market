package com.campusmarket.m02item.service;

import java.util.List;

/**
 * B 对 A（M11 独立个人系统通知）的批量通知契约适配端口。
 * 正式集成环境下通知服务必须存在；缺失或调用失败时抛出错误使发布事务回滚，不静默跳过。
 */
public interface SubscriptionNotificationPort {

    /**
     * 在商品发布事务内调用：由通知服务统一完成本人商品校验、双向拉黑复核、
     * user_id + type + ref_id 幂等去重与通知写入；返回实际新增通知数量。
     */
    int notifySubscriptionMatches(long sellerId, long itemId, String itemTitle, List<Long> recipientIds);
}