package com.campusmarket.m02item.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.service.ItemRelatedService;
import com.campusmarket.m02item.support.CurrentUser;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** M11 相关推荐（基础匹配）HTTP 入口：同分类在售商品，已按 M13 拉黑关系过滤。 */
@RestController
@RequestMapping("/api/v1/items")
public class ItemRelatedController {

    private final ItemRelatedService itemRelatedService;
    private final CurrentUser currentUser;

    public ItemRelatedController(ItemRelatedService itemRelatedService, CurrentUser currentUser) {
        this.itemRelatedService = itemRelatedService;
        this.currentUser = currentUser;
    }

    /** 商品详情页“相关推荐”区块；limit 默认 4，最大 8。 */
    @GetMapping("/{id}/related")
    public ApiResponse<List<ItemCardVO>> related(@PathVariable Long id,
                                                 @RequestParam(defaultValue = "4") int limit,
                                                 HttpSession session) {
        Long viewerId = currentUser.requireUserId(session);
        return ApiResponse.ok(itemRelatedService.related(id, viewerId, limit));
    }
}