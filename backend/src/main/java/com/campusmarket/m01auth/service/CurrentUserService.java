package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import java.io.Serializable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {
    public record Principal(long userId) implements Serializable { }
    private final AccountRepository accounts;
    public CurrentUserService(AccountRepository accounts) { this.accounts=accounts; }
    public Account requireCurrentUser() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if (auth==null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Principal principal)) {
            throw new M01Exception(401,"SESSION_EXPIRED","请先登录");
        }
        return requireActive(principal.userId());
    }
    public long requireCurrentUserId() { return requireCurrentUser().id(); }
    public Account requireActive(long userId) {
        Account account=accounts.find(userId).orElseThrow(() -> new M01Exception(401,"SESSION_EXPIRED","会话已失效"));
        if (!"active".equals(account.status())) throw new M01Exception(403,"ACCOUNT_BANNED","账号已被封禁");
        return account;
    }
}
