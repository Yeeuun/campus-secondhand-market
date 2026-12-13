package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.repository.AccountRepository;
import org.springframework.stereotype.Service;

/** Internal module boundary. Never exposes email or authentication material. */
@Service
public class UserDirectoryService {
    public record User(long id, String nickname, String avatarUrl, String status) {}
    private final AccountRepository accounts;
    public UserDirectoryService(AccountRepository accounts) { this.accounts = accounts; }
    public User find(long id) { return map(accounts.find(id).orElse(null)); }
    /** Caller owns a transaction; lock participants in ascending ID order. */
    public User lock(long id) { return map(accounts.lock(id).orElse(null)); }
    private User map(com.campusmarket.m01auth.entity.Account account) {
        return account == null ? null : new User(account.id(), account.nickname(), account.avatarUrl(), account.status());
    }
}
