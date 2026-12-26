package com.campusmarket.integration.m11;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.service.AccountLockPort;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.service.SubscriptionMatchPort;
import com.campusmarket.m13block.service.BlockService;
import com.campusmarket.m11notification.NotificationRepository;
import com.campusmarket.m11notification.NotificationService;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * B 商品首次发布 → 真实 A 通知服务（M11）联调测试：
 * 使用真实 NotificationService、NotificationRepository 与适配器，H2 校验通知落库、拉黑复核和事务回滚。
 */
class ItemPublishM11NotificationIntegrationTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final AccountLockPort accountLock = mock(AccountLockPort.class);
    private final SubscriptionMatchPort subscriptionMatch = mock(SubscriptionMatchPort.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final UserDirectoryService users = mock(UserDirectoryService.class);
    private final BlockService blocks = mock(BlockService.class);
    private final List<Collection<Long>> lockedRequests = new ArrayList<>();
    private JdbcTemplate jdbc;
    private TransactionTemplate transactions;
    private ItemService itemService;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:m11-publish-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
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
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        NotificationService notificationService =
                new NotificationService(new NotificationRepository(jdbc), currentUser, users, blocks);
        M11SubscriptionNotificationAdapter adapter = new M11SubscriptionNotificationAdapter(notificationService);

        when(accountLock.lockActive(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            lockedRequests.add(new ArrayList<>(ids));
            return Set.copyOf(ids);
        });
        when(users.find(anyLong())).thenAnswer(invocation -> active(invocation.getArgument(0)));
        when(users.lock(anyLong())).thenAnswer(invocation -> active(invocation.getArgument(0)));
        when(blocks.blockedRelations(anyLong(), any())).thenReturn(Set.of());

        when(subscriptionMatch.matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any()))
                .thenReturn(List.of(9L, 3L, 9L));
        when(subscriptionMatch.excludeBlockedRecipients(eq(7L), any())).thenReturn(List.of(3L, 9L));
        when(items.insert(eq(7L), eq(1L), eq("九成新 高数教材"), any(BigDecimal.class), eq(2),
                anyString(), eq(ItemStatus.ON_SALE), eq(ItemStatus.AUDIT_PENDING))).thenReturn(100L);

        itemService = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(accountLock), provider(null), provider(null),
                subscriptionMatch, adapter, provider(null), new MockEnvironment());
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

    private static ItemSaveRequest request() {
        return new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("25.00"), 2,
                "几乎全新，图书馆门口面交", List.of("/uploads/202612/book.jpg"));
    }

    @Test
    @DisplayName("真实 M11 服务按发布事务写入两位收件人的 subscription_match 通知且去重")
    void publishWritesSubscriptionMatchNotificationsThroughRealM11Service() {
        ItemSaveResult result = transactions.execute(status ->
                itemService.publishWithKeywords(request(), 7L, List.of()));

        assertEquals(100L, result.id());
        assertEquals(List.of(3L, 7L, 9L), lockedRequests.get(0));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM user_notification", Integer.class));
        assertEquals(List.of(3L, 9L), jdbc.queryForList(
                "SELECT user_id FROM user_notification WHERE ref_id = 100 ORDER BY user_id", Long.class));
        assertEquals("subscription_match", jdbc.queryForObject(
                "SELECT type FROM user_notification WHERE user_id = 3", String.class));
        assertEquals("item", jdbc.queryForObject(
                "SELECT ref_type FROM user_notification WHERE user_id = 3", String.class));
        assertEquals("您关注的商品「九成新 高数教材」已上架，点击查看详情。", jdbc.queryForObject(
                "SELECT content FROM user_notification WHERE user_id = 3", String.class));
        verify(currentUser, never()).requireCurrentUserId();
    }

    @Test
    @DisplayName("真实 M11 服务对任意方向拉黑收件人再次过滤，不生成通知")
    void realM11ServiceFiltersBlockedRecipientAgain() {
        when(blocks.blockedRelations(eq(7L), any())).thenReturn(Set.of(9L));

        transactions.execute(status -> itemService.publishWithKeywords(request(), 7L, List.of()));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_notification", Integer.class));
        assertEquals(List.of(3L), jdbc.queryForList(
                "SELECT user_id FROM user_notification WHERE ref_id = 100", Long.class));
    }

    @Test
    @DisplayName("外层发布事务回滚时真实 M11 通知一起回滚")
    void outerPublishRollbackRollsBackRealM11Notification() {
        transactions.executeWithoutResult(status -> {
            itemService.publishWithKeywords(request(), 7L, List.of());
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM user_notification", Integer.class));
            status.setRollbackOnly();
        });

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM user_notification", Integer.class));
    }
}