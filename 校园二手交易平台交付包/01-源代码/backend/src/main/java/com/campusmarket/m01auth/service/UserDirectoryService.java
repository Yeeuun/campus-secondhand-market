package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.repository.AccountRepository;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Internal module boundary; only the administrator directory projection contains email. */
@Service
public class UserDirectoryService {
    public record User(long id, String nickname, String avatarUrl, String status, String role) {
        public User(long id, String nickname, String avatarUrl, String status) {
            this(id, nickname, avatarUrl, status, null);
        }
        @JsonIgnore public String role() { return role; }
    }
    public record AdminUser(long id, String email, String nickname, String role, String status,
                            java.time.Instant registeredAt) {}
    private final AccountRepository accounts;
    public UserDirectoryService(AccountRepository accounts) { this.accounts = accounts; }
    public User find(long id) { return map(accounts.find(id).orElse(null)); }
    public List<AdminUser> listForAdmin() {
        return accounts.findAllForAdmin().stream().map(account -> new AdminUser(account.id(), account.email(),
                account.nickname(), account.role(), account.status(), account.registeredAt())).toList();
    }
    /** Caller owns a transaction; lock participants in ascending ID order. */
    public User lock(long id) { return map(accounts.lock(id).orElse(null)); }
    /** Locks every distinct account in ID order until the caller's writable transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<User> lockAll(Collection<Long> ids) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("账号预锁需要调用方已有的可写事务");
        }
        if (ids == null) throw M01Exception.invalid("用户 ID 列表不能为空");
        TreeSet<Long> ordered = new TreeSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0) throw M01Exception.invalid("用户 ID 必须为正整数");
            ordered.add(id);
        }
        List<User> locked = new ArrayList<>(ordered.size());
        for (long id : ordered) {
            locked.add(map(accounts.lock(id).orElseThrow(
                    () -> new M01Exception(404, "USER_NOT_FOUND", "用户不存在"))));
        }
        return List.copyOf(locked);
    }
    private User map(com.campusmarket.m01auth.entity.Account account) {
        return account == null ? null : new User(account.id(), account.nickname(), account.avatarUrl(), account.status(), account.role());
    }
}
