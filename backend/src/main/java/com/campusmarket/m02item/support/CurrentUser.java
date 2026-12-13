package com.campusmarket.m02item.support;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

/**
 * 登录态读取。按 docs/INTEGRATION.md §3，用户身份只来自后端 Session，不接收前端提交的 userId。
 * Session 键名与 A 模块约定：userId（Long）、role（String，admin / user）。
 */
@Component
public class CurrentUser {

    public static final String SESSION_USER_ID = "userId";
    public static final String SESSION_ROLE = "role";

    /** 未登录或会话过期一律 401，由 A 的登录页处理回跳。 */
    public Long requireUserId(HttpSession session) {
        Object value = session == null ? null : session.getAttribute(SESSION_USER_ID);
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw new BizException(ErrorCode.SESSION_EXPIRED, "登录态已失效，请重新登录");
    }

    /** 管理员判定沿用 A 写入 Session 的角色，M08 的审核入口由 E 负责鉴权。 */
    public boolean isAdmin(Long userId, HttpSession session) {
        return userId != null && session != null && "admin".equals(session.getAttribute(SESSION_ROLE));
    }
}
