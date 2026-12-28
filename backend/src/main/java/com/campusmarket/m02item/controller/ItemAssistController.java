package com.campusmarket.m02item.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.dto.ItemAssistRequest;
import com.campusmarket.m02item.dto.ItemAssistResponse;
import com.campusmarket.m02item.service.ItemAssistService;
import com.campusmarket.m02item.support.CurrentUser;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * M12 发布辅助 HTTP 入口：只返回建议，不写库、不提交商品。
 * 未配置 AI 模型时由本地规则兜底，接口仍可用。
 */
@RestController
@RequestMapping("/api/v1/items")
public class ItemAssistController {

    private final ItemAssistService itemAssistService;
    private final CurrentUser currentUser;

    public ItemAssistController(ItemAssistService itemAssistService, CurrentUser currentUser) {
        this.itemAssistService = itemAssistService;
        this.currentUser = currentUser;
    }

    /** 根据已填写的标题/描述/成色/分类生成发布建议。 */
    @PostMapping("/assist")
    public ApiResponse<ItemAssistResponse> assist(@Valid @RequestBody ItemAssistRequest request,
                                                  HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(itemAssistService.assist(request));
    }
}