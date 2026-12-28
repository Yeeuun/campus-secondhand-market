package com.campusmarket.m05message.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import com.campusmarket.m05message.service.M05Exception;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationEligibilityController {
    public record BuyerEligibility(long itemId, boolean hasConversation, boolean canOrder) {}

    private final CurrentUserService current;
    private final ItemMessagingQuery items;
    private final UserDirectoryService users;
    private final ConversationEligibilityService eligibility;

    public ConversationEligibilityController(CurrentUserService current, ItemMessagingQuery items,
            UserDirectoryService users, ConversationEligibilityService eligibility) {
        this.current = current;
        this.items = items;
        this.users = users;
        this.eligibility = eligibility;
    }

    @GetMapping("/by-item/{itemId}/me")
    public ApiResponse<BuyerEligibility> mine(@PathVariable long itemId) {
        long actor = current.requireCurrentUserId();
        if (itemId <= 0) throw new M05Exception(400, "INVALID_INPUT", "商品 ID 不合法");
        ItemMessagingQuery.Item item = items.find(itemId);
        if (item == null) throw new M05Exception(404, "ITEM_NOT_FOUND", "商品不存在");
        boolean hasConversation = actor != item.sellerId()
                && eligibility.hasPriorConversation(itemId, actor, item.sellerId());
        UserDirectoryService.User seller = users.find(item.sellerId());
        boolean canOrder = hasConversation && "on_sale".equals(item.status())
                && seller != null && "active".equals(seller.status());
        return ApiResponse.ok(new BuyerEligibility(itemId, hasConversation, canOrder));
    }
}
