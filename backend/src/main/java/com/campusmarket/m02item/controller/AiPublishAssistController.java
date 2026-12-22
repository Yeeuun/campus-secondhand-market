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

/** SRS V2.6 契约路径 /api/v1/ai/publish-assist，与既有 /api/v1/items/assist 等价。 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiPublishAssistController {

    private final ItemAssistService itemAssistService;
    private final CurrentUser currentUser;

    public AiPublishAssistController(ItemAssistService itemAssistService, CurrentUser currentUser) {
        this.itemAssistService = itemAssistService;
        this.currentUser = currentUser;
    }

    @PostMapping("/publish-assist")
    public ApiResponse<ItemAssistResponse> assist(@Valid @RequestBody ItemAssistRequest request,
                                                  HttpSession session) {
        currentUser.requireUserId(session);
        return ApiResponse.ok(itemAssistService.assist(request));
    }
}