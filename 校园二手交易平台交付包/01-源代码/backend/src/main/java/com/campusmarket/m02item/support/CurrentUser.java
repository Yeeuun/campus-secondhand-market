package com.campusmarket.m02item.support;

import com.campusmarket.m01auth.service.CurrentUserService;
import org.springframework.stereotype.Component;

/**
 * B 对 A 身份服务的适配。角色和状态每次从账号服务读取，不信任请求参数或旧 Session role。
 */
@Component
public class CurrentUser {

    /** Retained for the isolated legacy preview filter; production reads the A SecurityContext service below. */
    public static final String SESSION_USER_ID = "userId";
    public static final String SESSION_ROLE = "role";

    private final CurrentUserService identity;

    public CurrentUser(CurrentUserService identity) { this.identity = identity; }

    /** 未登录或会话过期一律 401，由 A 的登录页处理回跳。 */
    public Long requireUserId(jakarta.servlet.http.HttpSession ignored) {
        return identity.requireCurrentUserId();
    }

    /** 管理员判定沿用 A 写入 Session 的角色，M08 的审核入口由 E 负责鉴权。 */
    public boolean isAdmin(Long userId, jakarta.servlet.http.HttpSession ignored) {
        var current = identity.requireCurrentIdentity();
        return current.userId() == userId && "admin".equals(current.role());
    }
}
