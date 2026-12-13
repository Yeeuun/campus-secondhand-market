package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AdminAccessInterceptor implements HandlerInterceptor {
    private final ObjectMapper objectMapper;

    public AdminAccessInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (request.getUserPrincipal() == null) {
            writeError(response, HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录管理员账号。");
            return false;
        }
        if (!request.isUserInRole("ADMIN")) {
            writeError(response, HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "当前账号无权访问管理端。");
            return false;
        }
        return true;
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message) throws Exception {
        response.setStatus(status.value());
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(code, message));
    }
}
