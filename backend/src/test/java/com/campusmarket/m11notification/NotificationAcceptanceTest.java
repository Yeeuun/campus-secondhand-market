package com.campusmarket.m11notification;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.ProfileQueries;
import com.campusmarket.m13block.service.BlockService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:m11;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql,classpath:m11-test-schema.sql",
        "m05.dev-items-enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(NotificationAcceptanceTest.ProfileSupport.class)
class NotificationAcceptanceTest {
    @TestConfiguration static class ProfileSupport {
        @Bean @Primary ProfileQueries.Items notificationProfileItems() { return new ProfileQueries.Items() {
            public ProfileQueries.Section findOnSale(long id) { return ProfileQueries.Section.disconnected(); }
            public ProfileQueries.Section findSold(long id) { return ProfileQueries.Section.disconnected(); }
        }; }
        @Bean @Primary ProfileQueries.Reviews notificationProfileReviews() {
            return id -> ProfileQueries.Section.disconnected();
        }
    }
    @Autowired AccountRepository accounts;
    @Autowired NotificationService service;
    @Autowired BlockService blocks;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    Account recipient, seller, other;
    long itemId;

    @BeforeEach void setup() {
        recipient = account(); seller = account(); other = account();
        itemId = Math.abs(UUID.randomUUID().getMostSignificantBits()) + 1;
    }
    Account account() { return accounts.create("m11-" + UUID.randomUUID() + "@mail.szpu.edu.cn", Instant.now()); }
    UsernamePasswordAuthenticationToken auth(Account account) {
        return new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(account.id()), null, List.of());
    }
    boolean publish(long recipientId, long sellerId, long refId) {
        return transaction.execute(status -> service.notifySubscriptionMatch(recipientId, sellerId, refId, "测试教材"));
    }
    long count(long refId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_notification WHERE ref_id=?", Long.class, refId);
    }

    @Test void tcP21106BatchDeduplicatesFiltersAndRollsBack() {
        assertThatThrownBy(() -> service.notifySubscriptionMatches(seller.id(), itemId, "教材", List.of(recipient.id())))
                .isInstanceOf(IllegalTransactionStateException.class);
        transaction.executeWithoutResult(status -> {
            assertThat(service.notifySubscriptionMatches(seller.id(), itemId, "教材", List.of())).isZero();
            assertThat(service.notifySubscriptionMatches(seller.id(), itemId, "教材",
                    List.of(recipient.id(), other.id(), recipient.id(), seller.id(), Long.MAX_VALUE))).isEqualTo(2);
            assertThat(service.notifySubscriptionMatches(seller.id(), itemId, "教材", List.of(other.id(), recipient.id()))).isZero();
            status.setRollbackOnly();
        });
        assertThat(count(itemId)).isZero();
    }

    @Test void tcP21107BatchConcurrentAndBlocked() throws Exception {
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth(recipient));
        try { blocks.block(seller.id()); }
        finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var task = (java.util.concurrent.Callable<Integer>) () -> {
                start.await();
                return transaction.execute(status -> service.notifySubscriptionMatches(seller.id(), itemId, "教材",
                        List.of(recipient.id(), other.id(), other.id())));
            };
            var first = pool.submit(task); var second = pool.submit(task); start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(1, 0);
            assertThat(count(itemId)).isEqualTo(1);
        } finally { pool.shutdown(); }
    }

    @Test void tcP21102SubscriptionDeduplicatesMultipleKeywordsAndKeepsConversationsUntouched() {
        assertThatThrownBy(() -> service.notifySubscriptionMatch(recipient.id(), seller.id(), itemId, "测试教材"))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(publish(recipient.id(), seller.id(), itemId)).isTrue();
        assertThat(publish(recipient.id(), seller.id(), itemId)).isFalse();
        assertThat(count(itemId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversation", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message", Long.class)).isZero();
    }

    @Test void tcP21103SelfBlockAndRollbackDoNotCreateNotification() {
        assertThat(publish(seller.id(), seller.id(), itemId)).isFalse();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth(recipient));
        try { blocks.block(seller.id()); }
        finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        assertThat(publish(recipient.id(), seller.id(), itemId)).isFalse();
        assertThat(count(itemId)).isZero();
        long second = itemId + 1;
        transaction.execute(status -> {
            service.notifySubscriptionMatch(other.id(), seller.id(), second, "回滚商品");
            status.setRollbackOnly();
            return null;
        });
        assertThat(count(second)).isZero();
    }

    @Test void tcP21104ConcurrentDuplicateCreatesOneRecord() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var task = (java.util.concurrent.Callable<Boolean>) () -> {
                ready.countDown(); start.await();
                return publish(recipient.id(), seller.id(), itemId);
            };
            var a = pool.submit(task); var b = pool.submit(task);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue(); start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(count(itemId)).isEqualTo(1);
        } finally { pool.shutdown(); }
    }

    @Test void tcP21105RestAuthCsrfOwnershipPaginationAndReadState() throws Exception {
        publish(recipient.id(), seller.id(), itemId);
        publish(recipient.id(), seller.id(), itemId + 1);
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/notifications").with(authentication(auth(recipient))).param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.unreadCount").value(2))
                .andExpect(jsonPath("$.data.nextBeforeId").isNumber());
        var id = jdbc.queryForObject("SELECT MAX(id) FROM user_notification WHERE user_id=?", Long.class, recipient.id());
        mvc.perform(get("/api/v1/notifications").with(authentication(auth(recipient)))
                        .param("beforeId", String.valueOf(id)).param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.nextBeforeId").isEmpty());
        mvc.perform(get("/api/v1/notifications").with(authentication(auth(recipient))).param("limit", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/notifications/" + id + "/read").with(authentication(auth(recipient))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/notifications/" + id + "/read").with(authentication(auth(other))).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/notifications/" + id + "/read").with(authentication(auth(recipient))).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/notifications/" + id + "/read").with(authentication(auth(recipient))).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/notifications").with(authentication(auth(other))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(0));
        mvc.perform(put("/api/v1/notifications/read-all").with(authentication(auth(recipient))).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(1));
        mvc.perform(get("/api/v1/notifications").with(authentication(auth(recipient))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(0))
                .andExpect(jsonPath("$.data.items[0].refType").value("item"));
    }
}
