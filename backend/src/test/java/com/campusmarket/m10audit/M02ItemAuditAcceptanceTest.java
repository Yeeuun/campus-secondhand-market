package com.campusmarket.m10audit;

import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.service.AccountLockPort;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.service.SubscriptionMatchPort;
import com.campusmarket.m02item.service.SubscriptionNotificationPort;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * B（M02）接入 M10 统一 AI 审核的验收：真实 AsyncAiAuditIntake + 真实审核记录表（H2），
 * 验证提交后送审、事务回滚不送审、同一编辑重试幂等、新编辑生成新版本标识。
 */
class M02ItemAuditAcceptanceTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final AccountLockPort accountLock = mock(AccountLockPort.class);
    private final SubscriptionMatchPort subscriptionMatch = mock(SubscriptionMatchPort.class);
    private final SubscriptionNotificationPort subscriptionNotification = mock(SubscriptionNotificationPort.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate transactions;
    private ItemService service;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute(Files.readString(Path.of("../database/migrations/V011__m10_ai_audit_record.sql"))
                .replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        AuditDeliveryTestSchema.apply(jdbc);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        AsyncAiAuditIntake intake = new AsyncAiAuditIntake(
                new LocalAuditModel("success"), new AiAuditRepository(jdbc), mock(ApplicationEventPublisher.class));
        when(accountLock.isActiveLocked(anyLong())).thenReturn(true);
        when(accountLock.lockActive(anyCollection())).thenReturn(Set.of(7L));
        when(subscriptionMatch.matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any())).thenReturn(List.of());
        when(subscriptionMatch.excludeBlockedRecipients(anyLong(), any())).thenReturn(List.of());
        service = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(accountLock), provider(null), provider(intake),
                subscriptionMatch, subscriptionNotification, provider(null), new MockEnvironment());
    }

    @Test
    @DisplayName("发布事务提交后异步生成一条 item 审核记录")
    void publishSubmitsItemAuditOnceAfterCommit() throws Exception {
        when(items.insert(eq(7L), anyLong(), anyString(), any(BigDecimal.class), anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(42L);
        var request = new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("25.00"), 2,
                "联系我微信 abc12345 或 13812345678", List.of("/uploads/202612/book.jpg"));

        var result = transactions.execute(status -> service.publish(request, 7L));

        assertEquals(42L, result.id());
        await(() -> countFor(42L, null) == 1);
        assertEquals("item-publish-42", jdbc.queryForObject(
                "SELECT source_key FROM ai_audit_record WHERE target_type='item' AND target_id=42", String.class));
        await(() -> "success".equals(jdbc.queryForObject(
                "SELECT status FROM ai_audit_record WHERE target_type='item' AND target_id=42", String.class)));
        assertEquals("low", jdbc.queryForObject(
                "SELECT risk_level FROM ai_audit_record WHERE target_type='item' AND target_id=42", String.class));
    }

    @Test
    @DisplayName("发布事务回滚时不送审")
    void rollbackPublishDoesNotSubmitAudit() throws Exception {
        when(items.insert(eq(7L), anyLong(), anyString(), any(BigDecimal.class), anyInt(), anyString(), anyString(), anyString()))
                .thenReturn(43L);
        var request = new ItemSaveRequest("回滚商品", 1L, new BigDecimal("10.00"), 2, "描述", List.of("/uploads/202612/book.jpg"));

        transactions.executeWithoutResult(status -> {
            service.publish(request, 7L);
            status.setRollbackOnly();
        });

        Thread.sleep(300);
        assertEquals(0, countFor(43L, null));
    }

    @Test
    @DisplayName("编辑同一内容重试沿用同一标识不重复送审，内容变化生成新标识")
    void updateUsesStableSourceKeyPerRevision() throws Exception {
        when(items.findByIdForUpdate(42L)).thenReturn(new Item(42L, 7L, 1L, "旧标题", new BigDecimal("20.00"), 2, "旧描述",
                ItemStatus.ON_SALE, ItemStatus.AUDIT_PENDING, null, null, null, null));
        var firstEdit = new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("25.00"), 2, "几乎全新", List.of("/uploads/202612/book.jpg"));
        transactions.executeWithoutResult(status -> service.update(42L, firstEdit, 7L));
        await(() -> countFor(42L, null) == 1);

        // 同一内容重试：同一 sourceKey 被 M10 唯一索引去重，不产生第二条记录
        transactions.executeWithoutResult(status -> service.update(42L, firstEdit, 7L));
        Thread.sleep(300);
        assertEquals(1, countFor(42L, null));

        // 新一次编辑内容变化：生成新版本标识，新增一条记录
        var secondEdit = new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("22.00"), 2, "降价出，几乎全新", List.of("/uploads/202612/book.jpg"));
        transactions.executeWithoutResult(status -> service.update(42L, secondEdit, 7L));
        await(() -> countFor(42L, null) == 2);

        List<String> keys = jdbc.queryForList(
                "SELECT source_key FROM ai_audit_record WHERE target_type='item' AND target_id=42 ORDER BY id", String.class);
        assertEquals(2, keys.size());
        assertNotEquals(keys.get(0), keys.get(1));
        assertTrue(keys.get(0).startsWith("item-update-42-"), keys.get(0));
        assertTrue(keys.get(1).startsWith("item-update-42-"), keys.get(1));
    }

    private int countFor(long itemId, String status) {
        Integer count = status == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='item' AND target_id=?", Integer.class, itemId)
                : jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='item' AND target_id=? AND status=?", Integer.class, itemId, status);
        return count == null ? 0 : count;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(condition.getAsBoolean(), "等待异步审核结果超时");
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}