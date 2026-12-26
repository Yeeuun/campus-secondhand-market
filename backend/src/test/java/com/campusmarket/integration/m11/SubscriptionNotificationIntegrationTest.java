package com.campusmarket.integration.m11;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.service.AccountLockPort;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m03search.repository.KeywordSubscriptionRepository;
import com.campusmarket.m03search.service.KeywordSubscriptionMatchService;
import com.campusmarket.m11notification.NotificationRepository;
import com.campusmarket.m11notification.NotificationService;
import com.campusmarket.m13block.repository.BlockRepository;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 订阅提醒真实联调验收（H2 真实表 + 真实 B 匹配服务 + 真实 M13 拉黑服务 + 真实 A M11 通知服务）：
 * 同一用户命中多个订阅词只产生一条通知；本人商品、设置价格不符及任一方向拉黑对象都不产生通知。
 */
class SubscriptionNotificationIntegrationTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final AccountLockPort accountLock = mock(AccountLockPort.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final UserDirectoryService users = mock(UserDirectoryService.class);
    private final List<Collection<Long>> lockRequests = new ArrayList<>();
    private JdbcTemplate jdbc;
    private TransactionTemplate transactions;
    private ItemService itemService;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:sub-notify-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE keyword_subscription (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    keyword VARCHAR(30) NOT NULL,
                    category_id BIGINT NULL,
                    max_price DECIMAL(10, 2) NULL,
                    enabled TINYINT(1) NOT NULL DEFAULT 1,
                    created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    UNIQUE (user_id, keyword)
                )
                """);
        jdbc.execute("""
                CREATE TABLE user_block (
                    blocker_id BIGINT NOT NULL,
                    blocked_id BIGINT NOT NULL,
                    created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    PRIMARY KEY (blocker_id, blocked_id)
                )
                """);
        jdbc.execute("""
                CREATE TABLE user_notification (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    type VARCHAR(32) NOT NULL,
                    title VARCHAR(120) NOT NULL,
                    content VARCHAR(500) NOT NULL,
                    ref_type VARCHAR(32) NOT NULL,
                    ref_id BIGINT NOT NULL,
                    is_read TINYINT(1) NOT NULL DEFAULT 0,
                    created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    UNIQUE (user_id, type, ref_id)
                )
                """);
        jdbc.update("""
                INSERT INTO keyword_subscription (user_id, keyword, category_id, max_price, enabled) VALUES
                (3, '教材', 1, 30.00, 1),
                (3, '高数', NULL, NULL, 1),
                (4, '教材', NULL, NULL, 1),
                (5, '教材', NULL, NULL, 1),
                (6, '教材', 1, 10.00, 1),
                (7, '教材', NULL, NULL, 1)
                """);
        // 7 拉黑 4（卖家→收件人）；5 拉黑 7（收件人→卖家），两个方向都必须过滤
        jdbc.update("INSERT INTO user_block (blocker_id, blocked_id) VALUES (7, 4), (5, 7)");

        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        BlockService blockService = new BlockService(currentUser, users, new BlockRepository(jdbc));
        KeywordSubscriptionMatchService matchService = new KeywordSubscriptionMatchService(
                new KeywordSubscriptionRepository(jdbc), provider(null), provider(blockService));
        NotificationService notificationService =
                new NotificationService(new NotificationRepository(jdbc), currentUser, users, blockService);
        M11SubscriptionNotificationAdapter notification = new M11SubscriptionNotificationAdapter(notificationService);

        when(accountLock.lockActive(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            lockRequests.add(new ArrayList<>(ids));
            return Set.copyOf(ids);
        });
        when(users.find(anyLong())).thenAnswer(invocation -> active(invocation.getArgument(0)));
        when(users.lock(anyLong())).thenAnswer(invocation -> active(invocation.getArgument(0)));
        when(items.insert(anyLong(), anyLong(), any(), any(), any(Integer.class), any(), any(), any()))
                .thenReturn(200L);

        itemService = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(accountLock), provider(null), provider(null),
                matchService, notification, provider(null), new MockEnvironment());
    }

    private static UserDirectoryService.User active(long id) {
        return new UserDirectoryService.User(id, "用户" + id, null, "active");
    }

    private static <T> ObjectProvider<T> provider(T value) {
        @SuppressWarnings("unchecked")
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @Test
    @DisplayName("同一用户命中多个订阅词只生成一条通知；本人、价格不符及双向拉黑对象均不通知")
    void multipleKeywordMatchesDeduplicateAndRespectSelfAndBlocks() {
        ItemSaveRequest request = new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("25.00"), 2,
                "几乎全新，图书馆门口面交", List.of("/uploads/202612/book.jpg"));

        transactions.executeWithoutResult(status -> itemService.publishWithKeywords(request, 7L, List.of()));

        assertEquals(List.of(3L, 4L, 5L, 7L), lockRequests.get(0));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_notification", Integer.class));
        assertEquals(List.of(3L), jdbc.queryForList(
                "SELECT user_id FROM user_notification WHERE type = 'subscription_match' AND ref_id = 200", Long.class));
        assertEquals("您关注的商品「九成新 高数教材」已上架，点击查看详情。", jdbc.queryForObject(
                "SELECT content FROM user_notification WHERE user_id = 3", String.class));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_notification WHERE user_id IN (4, 5, 6, 7)", Integer.class));
    }
}