package com.campusmarket.integration.m11;

import com.campusmarket.m11notification.NotificationService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 适配器直接把批量通知委托给 A 的 M11 通知服务，异常原样抛出以触发事务回滚。 */
class M11SubscriptionNotificationAdapterTest {

    @Test
    @DisplayName("批量通知透传卖家、商品、标题和收件人列表并返回新增条数")
    void delegatesBatchNotificationToM11Service() {
        NotificationService service = mock(NotificationService.class);
        when(service.notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L, 5L))).thenReturn(2);
        M11SubscriptionNotificationAdapter adapter = new M11SubscriptionNotificationAdapter(service);

        int inserted = adapter.notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L, 5L));

        assertEquals(2, inserted);
        verify(service).notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L, 5L));
    }

    @Test
    @DisplayName("收件人列表为 null 时归一化为空列表，空列表结果返回 0")
    void nullRecipientListBecomesEmptyList() {
        NotificationService service = mock(NotificationService.class);
        when(service.notifySubscriptionMatches(7L, 100L, "高数教材", List.of())).thenReturn(0);
        M11SubscriptionNotificationAdapter adapter = new M11SubscriptionNotificationAdapter(service);

        int inserted = adapter.notifySubscriptionMatches(7L, 100L, "高数教材", null);

        assertEquals(0, inserted);
        verify(service).notifySubscriptionMatches(7L, 100L, "高数教材", List.of());
    }

    @Test
    @DisplayName("通知服务异常原样抛出，由发布事务统一回滚")
    void propagatesNotificationFailureForTransactionRollback() {
        NotificationService service = mock(NotificationService.class);
        IllegalStateException failure = new IllegalStateException("A writable publishing transaction is required");
        when(service.notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L))).thenThrow(failure);
        M11SubscriptionNotificationAdapter adapter = new M11SubscriptionNotificationAdapter(service);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> adapter.notifySubscriptionMatches(7L, 100L, "高数教材", List.of(3L)));

        assertSame(failure, thrown);
    }
}