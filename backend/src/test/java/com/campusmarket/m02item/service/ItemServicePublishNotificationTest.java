package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商品首次发布触发订阅通知：用户锁顺序、批量通知参数、事务回滚与编辑/重新上架不重复触发。
 * 用 H2 观测探针表验证通知写入与商品发布共用同一个事务。
 */
class ItemServicePublishNotificationTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final AccountLockPort accountLock = mock(AccountLockPort.class);
    private final SubscriptionMatchPort subscriptionMatch = mock(SubscriptionMatchPort.class);
    private final List<Collection<Long>> lockedRequests = new ArrayList<>();
    private JdbcTemplate probeJdbc;
    private TransactionTemplate transactions;
    private ItemService service;
    private SubscriptionNotificationPort notification;

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:publish-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        probeJdbc = new JdbcTemplate(dataSource);
        probeJdbc.execute("CREATE TABLE notification_probe (item_id BIGINT, seller_id BIGINT, recipient_id BIGINT)");
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        when(accountLock.lockActive(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            if (ids == null) {
                return Set.of();
            }
            lockedRequests.add(new ArrayList<>(ids));
            return Set.copyOf(ids);
        });
        notification = (sellerId, itemId, itemTitle, recipientIds) -> {
            for (Long recipient : recipientIds) {
                probeJdbc.update("INSERT INTO notification_probe (item_id, seller_id, recipient_id) VALUES (?, ?, ?)",
                        itemId, sellerId, recipient);
            }
            return recipientIds.size();
        };
        when(subscriptionMatch.matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any()))
                .thenReturn(List.of());
        when(subscriptionMatch.excludeBlockedRecipients(anyLong(), any())).thenReturn(List.of());
        service = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(accountLock), provider(null), provider(null),
                subscriptionMatch, notification, provider(null), new MockEnvironment());
    }

    private static ItemSaveRequest request(String title) {
        return new ItemSaveRequest(title, 1L, new BigDecimal("25.00"), 2,
                "几乎全新，图书馆门口面交", List.of("/uploads/202612/book.jpg"));
    }

    @Test
    @DisplayName("首次发布：卖家与收件人合并升序预锁，事务内按升序批量通知")
    void publishLocksParticipantsAscendingAndNotifiesInTransaction() {
        when(items.insert(eq(7L), eq(1L), eq("九成新 高数教材"), any(BigDecimal.class), eq(2),
                anyString(), eq(ItemStatus.ON_SALE), eq(ItemStatus.AUDIT_PENDING))).thenReturn(100L);
        when(subscriptionMatch.matchRecipientIds(eq(7L), eq(1L), any(BigDecimal.class),
                eq("九成新 高数教材"), anyString(), eq(List.of("课本")))).thenReturn(List.of(9L, 3L, 9L));
        when(subscriptionMatch.excludeBlockedRecipients(eq(7L), any())).thenReturn(List.of(3L, 9L));

        ItemSaveResult result = transactions.execute(status ->
                service.publishWithKeywords(request("  九成新 高数教材  "), 7L, List.of("课本")));

        assertEquals(100L, result.id());
        assertEquals(ItemStatus.ON_SALE, result.status());
        assertEquals(List.of(3L, 7L, 9L), lockedRequests.get(0));
        verify(subscriptionMatch).excludeBlockedRecipients(7L, List.of(3L, 9L));
        verify(subscriptionMatch).matchRecipientIds(eq(7L), eq(1L), eq(new BigDecimal("25.00")),
                eq("九成新 高数教材"), anyString(), eq(List.of("课本")));
        assertEquals(2, probeJdbc.queryForObject("SELECT COUNT(*) FROM notification_probe", Integer.class));
        assertEquals(List.of(3L, 9L), probeJdbc.queryForList(
                "SELECT recipient_id FROM notification_probe WHERE item_id = 100 ORDER BY recipient_id", Long.class));
    }

    @Test
    @DisplayName("发布事务回滚时通知写入一起回滚")
    void rollbackPublishRollsBackNotification() {
        when(items.insert(anyLong(), anyLong(), anyString(), any(), anyInt(), any(), anyString(), anyString()))
                .thenReturn(101L);
        when(subscriptionMatch.matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any()))
                .thenReturn(List.of(3L));
        when(subscriptionMatch.excludeBlockedRecipients(anyLong(), any())).thenReturn(List.of(3L));

        transactions.executeWithoutResult(status -> {
            service.publish(request("回滚测试教材"), 7L);
            status.setRollbackOnly();
        });

        assertEquals(0, probeJdbc.queryForObject("SELECT COUNT(*) FROM notification_probe", Integer.class));
    }

    @Test
    @DisplayName("通知服务缺失/失败时发布事务随之回滚，不静默跳过")
    void notificationFailurePropagates() {
        when(items.insert(anyLong(), anyLong(), anyString(), any(), anyInt(), any(), anyString(), anyString()))
                .thenReturn(102L);
        when(subscriptionMatch.matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any()))
                .thenReturn(List.of(3L));
        when(subscriptionMatch.excludeBlockedRecipients(anyLong(), any())).thenReturn(List.of(3L));
        service = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(accountLock), provider(null), provider(null),
                subscriptionMatch, (sellerId, itemId, title, recipientIds) -> {
                    throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "通知服务不可用");
                }, provider(null), new MockEnvironment());

        BizException error = assertThrows(BizException.class,
                () -> transactions.execute(status -> service.publish(request("通知失败教材"), 7L)));

        assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE, error.getErrorCode());
        assertEquals(0, probeJdbc.queryForObject("SELECT COUNT(*) FROM notification_probe", Integer.class));
    }

    @Test
    @DisplayName("卖家账号不可用时拒绝发布，不写商品也不发通知")
    void inactiveSellerRejected() {
        doReturn(Set.of(3L)).when(accountLock).lockActive(any());

        BizException error = assertThrows(BizException.class,
                () -> transactions.execute(status -> service.publish(request("封禁账号教材"), 7L)));

        assertEquals(ErrorCode.FORBIDDEN, error.getErrorCode());
        verify(items, never()).insert(anyLong(), anyLong(), anyString(), any(), anyInt(), any(), anyString(), anyString());
    }

    @Test
    @DisplayName("编辑与重新上架不触发订阅匹配和通知")
    void updateAndOnShelfDoNotNotify() {
        Item onSale = new Item(55L, 7L, 1L, "旧标题", new BigDecimal("20.00"), 2, "旧描述",
                ItemStatus.ON_SALE, ItemStatus.AUDIT_PENDING, null, null, null, null);
        when(items.findByIdForUpdate(55L)).thenReturn(onSale);
        when(accountLock.isActiveLocked(7L)).thenReturn(true);

        transactions.executeWithoutResult(status -> {
            service.update(55L, request("修改后的教材"), 7L);
            service.sellerOffShelf(55L, 7L);
        });
        Item offShelf = new Item(55L, 7L, 1L, "旧标题", new BigDecimal("20.00"), 2, "旧描述",
                ItemStatus.OFF_SHELF, ItemStatus.AUDIT_PENDING, ItemStatus.SOURCE_SELLER, null, null, null);
        when(items.findByIdForUpdate(55L)).thenReturn(offShelf);
        transactions.executeWithoutResult(status -> service.onShelf(55L, 7L));

        verify(subscriptionMatch, never()).matchRecipientIds(anyLong(), any(), any(), anyString(), any(), any());
        verify(subscriptionMatch, never()).excludeBlockedRecipients(anyLong(), any());
        assertEquals(0, probeJdbc.queryForObject("SELECT COUNT(*) FROM notification_probe", Integer.class));
        assertTrue(lockedRequests.isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}