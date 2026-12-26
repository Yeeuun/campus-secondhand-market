package com.campusmarket.m02item.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * B（M02/M03）提供给商品发布流程的关键词订阅匹配端口。
 * 实现由 M03 的订阅模块提供；商品发布事务内调用 {@link #matchRecipientIds} 与
 * {@link #excludeBlockedRecipients}，AI 语义扩展必须在进入发布事务前调用
 * {@link #semanticKeywordsOutsideTransaction}。
 */
public interface SubscriptionMatchPort {

    /**
     * 事务外语义扩展：仅在 M11 AI 路由可用且当前没有活动事务时调用模型，
     * 未配置、异常或已有事务时降级为本地同义词扩展，不接触任何数据库行锁。
     */
    List<String> semanticKeywordsOutsideTransaction(String title, String description);

    /**
     * 事务内本地匹配：按启用状态、可选分类、可选最高价过滤订阅，并用关键词、
     * 商品标题/描述及已生成的语义扩展词匹配；排除卖家本人，返回去重升序收件人 ID。
     */
    List<Long> matchRecipientIds(long sellerId, Long categoryId, BigDecimal price,
                                 String title, String description, List<String> expandedKeywords);

    /**
     * 在已锁定相关用户行之后调用：通过 M13 批量排除与卖家存在任一方向拉黑关系的收件人，
     * 返回去重升序结果；M13 不可用或查询异常时返回空列表（本次不发送通知）。
     */
    List<Long> excludeBlockedRecipients(long sellerId, List<Long> recipientIds);
}