package com.campusmarket.m01auth;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.AccountStatusService;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = H2OnlyTestDatabaseGuard.class)
class AccountPrelockTest {
    @Autowired UserDirectoryService users;
    @MockitoSpyBean AccountRepository accounts;
    @Autowired AccountStatusService statuses;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @Autowired SessionRegistry sessions;

    @BeforeEach void clearDatabase() {
        jdbc.update("DELETE FROM email_verification_code");
        jdbc.update("DELETE FROM `user`");
        SecurityContextHolder.clearContext();
    }
    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }
    private Account account() {
        return accounts.create("prelock-" + UUID.randomUUID() + "@mail.szpu.edu.cn", Instant.now());
    }
    private TransactionTemplate tx() { return new TransactionTemplate(manager); }

    @Test void locksDistinctIdsInAscendingOrderAndReturnsFreshStatus() {
        Account first = account(), second = account();
        jdbc.update("UPDATE `user` SET role='admin' WHERE id=?", second.id());
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=?", second.id());
        var locked = tx().execute(ignored -> users.lockAll(List.of(second.id(), first.id(), second.id())));
        assertThat(locked).extracting(UserDirectoryService.User::id).containsExactly(first.id(), second.id());
        assertThat(locked).extracting(UserDirectoryService.User::status).containsExactly("active", "banned");
        assertThat(locked).extracting(UserDirectoryService.User::role).containsExactly("user", "admin");
        var order = inOrder(accounts);
        order.verify(accounts).lock(first.id());
        order.verify(accounts).lock(second.id());
        verify(accounts, times(1)).lock(second.id());
    }

    @Test void requiresExistingWritableTransactionAndFailsOnMissingAccount() {
        assertThatThrownBy(() -> users.lockAll(List.of(1L))).isInstanceOf(IllegalTransactionStateException.class);
        TransactionTemplate readOnly = tx(); readOnly.setReadOnly(true);
        assertThatThrownBy(() -> readOnly.execute(ignored -> users.lockAll(List.of(1L))))
                .isInstanceOf(IllegalStateException.class);
        Account existing = account();
        assertThatThrownBy(() -> tx().execute(ignored -> users.lockAll(List.of(existing.id(), Long.MAX_VALUE))))
                .isInstanceOfSatisfying(M01Exception.class, e -> assertThat(e.code()).isEqualTo("USER_NOT_FOUND"));
        assertThatThrownBy(() -> tx().execute(ignored -> users.lockAll(List.of(existing.id(), 0L))))
                .isInstanceOfSatisfying(M01Exception.class, e -> assertThat(e.code()).isEqualTo("INVALID_INPUT"));
    }

    @Test void databaseFailurePropagates() {
        Account target = account();
        doThrow(new DataAccessResourceFailureException("synthetic failure")).when(accounts).lock(target.id());
        assertThatThrownBy(() -> tx().execute(ignored -> users.lockAll(List.of(target.id()))))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test void banJoinsOuterTransactionAndExpiresSessionOnlyAfterCommit() {
        Account admin = account(), target = account();
        jdbc.update("UPDATE `user` SET role='admin' WHERE id=?", admin.id());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(admin.id()), null, List.of()));
        String sessionId = "prelock-" + UUID.randomUUID();
        sessions.registerNewSession(sessionId, new CurrentUserService.Principal(target.id()));
        assertThatThrownBy(() -> tx().execute(ignored -> {
            users.lockAll(List.of(target.id()));
            statuses.setBanned(target.id(), true);
            throw new IllegalStateException("roll back outer transaction");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(accounts.find(target.id()).orElseThrow().status()).isEqualTo("active");
        assertThat(sessions.getSessionInformation(sessionId).isExpired()).isFalse();
        tx().executeWithoutResult(ignored -> {
            users.lockAll(List.of(target.id()));
            statuses.setBanned(target.id(), true);
            assertThat(sessions.getSessionInformation(sessionId).isExpired()).isFalse();
        });
        assertThat(accounts.find(target.id()).orElseThrow().status()).isEqualTo("banned");
        assertThat(sessions.getSessionInformation(sessionId).isExpired()).isTrue();
    }
}
