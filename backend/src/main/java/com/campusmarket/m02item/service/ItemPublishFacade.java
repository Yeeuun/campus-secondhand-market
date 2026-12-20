package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 商品发布编排：在进入 {@link ItemService} 的发布事务之前完成订阅语义扩展（可能调用 AI），
 * 避免在持有数据库行锁的事务内等待外部模型；随后由事务方法完成账号预锁、商品写入、
 * 本地关键词匹配与通知写入。
 */
@Service
public class ItemPublishFacade {

    private final ItemService itemService;
    private final SubscriptionMatchPort subscriptionMatch;

    public ItemPublishFacade(ItemService itemService, SubscriptionMatchPort subscriptionMatch) {
        this.itemService = itemService;
        this.subscriptionMatch = subscriptionMatch;
    }

    public ItemSaveResult publish(ItemSaveRequest request, Long sellerId) {
        List<String> expandedKeywords = List.of();
        if (request != null) {
            List<String> expanded = subscriptionMatch.semanticKeywordsOutsideTransaction(
                    request.title(), request.description());
            expandedKeywords = expanded == null ? List.of() : expanded;
        }
        return itemService.publishWithKeywords(request, sellerId, expandedKeywords);
    }
}