package com.campusmarket.m08admin.controller;

import com.campusmarket.m01auth.service.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Guards every M08 endpoint using M01's live server-side identity check. */
@Component
public class AdminAccessInterceptor implements HandlerInterceptor {
    private final CurrentUserService currentUserService;

    public AdminAccessInterceptor(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        currentUserService.requireAdmin();
        return true;
    }
}
