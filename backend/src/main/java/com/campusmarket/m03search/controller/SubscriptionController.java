package com.campusmarket.m03search.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.support.CurrentUser;
import com.campusmarket.m03search.dto.SubscriptionRequest;
import com.campusmarket.m03search.dto.SubscriptionVO;
import com.campusmarket.m03search.service.KeywordSubscriptionService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** M03 关键词订阅入口（SRS V2.6 第 5 章），所有操作均限定为当前登录用户本人数据。 */
@RestController
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {

    private final KeywordSubscriptionService subscriptionService;
    private final CurrentUser currentUser;

    public SubscriptionController(KeywordSubscriptionService subscriptionService, CurrentUser currentUser) {
        this.subscriptionService = subscriptionService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public ApiResponse<List<SubscriptionVO>> list(HttpSession session) {
        return ApiResponse.ok(subscriptionService.list(currentUser.requireUserId(session)));
    }

    @PostMapping
    public ApiResponse<SubscriptionVO> create(@Valid @RequestBody SubscriptionRequest request,
                                              HttpSession session) {
        return ApiResponse.ok(subscriptionService.create(currentUser.requireUserId(session), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<SubscriptionVO> update(@PathVariable Long id,
                                              @Valid @RequestBody SubscriptionRequest request,
                                              HttpSession session) {
        return ApiResponse.ok(subscriptionService.update(currentUser.requireUserId(session), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, HttpSession session) {
        subscriptionService.delete(currentUser.requireUserId(session), id);
        return ApiResponse.ok(null);
    }
}