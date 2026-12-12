package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.repository.AccountRepository;
import java.time.Clock;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AccountStatusService {
    private final AccountRepository accounts;
    private final CurrentUserService current;
    private final SessionRegistry sessions;
    private final Clock clock;
    public AccountStatusService(AccountRepository accounts,CurrentUserService current,SessionRegistry sessions,Clock clock) {
        this.accounts=accounts; this.current=current; this.sessions=sessions; this.clock=clock;
    }
    /** E calls this inside its orchestration transaction; authorization is rechecked here. */
    @Transactional
    public void setBanned(long targetUserId, boolean banned) {
        if (!"admin".equals(current.requireCurrentUser().role())) throw new M01Exception(403,"FORBIDDEN","需要管理员权限");
        if (!accounts.updateStatus(targetUserId,banned?"banned":"active",clock.instant())) {
            throw new M01Exception(404,"USER_NOT_FOUND","用户不存在");
        }
        if (banned) TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { expireSessions(targetUserId); }
        });
    }
    private void expireSessions(long id) {
        sessions.getAllSessions(new CurrentUserService.Principal(id),false).forEach(session -> session.expireNow());
    }
}
