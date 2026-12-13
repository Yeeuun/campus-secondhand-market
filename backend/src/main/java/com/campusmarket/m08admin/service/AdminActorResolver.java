package com.campusmarket.m08admin.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AdminActorResolver {
    public long requireAdminId(HttpServletRequest request) {
        if (request.getUserPrincipal() == null) {
            throw new AdminApiException(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "请先登录管理员账号。");
        }
        if (!request.isUserInRole("ADMIN")) {
            throw new AdminApiException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "当前账号无权访问管理端。");
        }
        Object authenticatedUserId = request.getAttribute("authenticatedUserId");
        try {
            if (authenticatedUserId instanceof Number number) {
                return number.longValue();
            }
            return Long.parseLong(String.valueOf(authenticatedUserId));
        } catch (NumberFormatException exception) {
            throw new AdminApiException(HttpStatus.FORBIDDEN, "ADMIN_ID_INVALID", "管理员身份信息无效。");
        }
    }
}
