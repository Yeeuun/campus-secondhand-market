package com.campusmarket.m02item.support;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 仅本机联调使用：用请求头 X-Debug-User-Id / X-Debug-Role 模拟 A 模块写入的登录态。
 * 默认关闭（m02.dev-auth 未配置）；A 模块上线后由 A 的认证流程写入同名 Session 属性。
 */
@Component
@ConditionalOnProperty(name = "m02.dev-auth", havingValue = "true")
public class DevAuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        String userId = httpRequest.getHeader("X-Debug-User-Id");
        if (userId != null && !userId.trim().isEmpty()) {
            HttpSession session = httpRequest.getSession(true);
            session.setAttribute(CurrentUser.SESSION_USER_ID, Long.valueOf(userId.trim()));
            String role = httpRequest.getHeader("X-Debug-Role");
            if (role != null && !role.trim().isEmpty()) {
                session.setAttribute(CurrentUser.SESSION_ROLE, role.trim());
            }
        }
        chain.doFilter(request, response);
    }
}
