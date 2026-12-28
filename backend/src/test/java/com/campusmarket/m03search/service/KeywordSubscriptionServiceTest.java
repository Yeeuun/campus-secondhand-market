package com.campusmarket.m03search.service;

import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m03search.dto.SubscriptionRequest;
import com.campusmarket.m03search.dto.SubscriptionVO;
import com.campusmarket.m03search.entity.KeywordSubscription;
import com.campusmarket.m03search.repository.KeywordSubscriptionRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 关键词订阅 CRUD：10 个上限、重复校验、归属校验与可选过滤条件。 */
class KeywordSubscriptionServiceTest {

    private final KeywordSubscriptionRepository repository = mock(KeywordSubscriptionRepository.class);
    private final CategoryQueryPort categories = mock(CategoryQueryPort.class);

    @SuppressWarnings("unchecked")
    private KeywordSubscriptionService service(CategoryQueryPort categoryPort) {
        ObjectProvider<CategoryQueryPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(categoryPort);
        return new KeywordSubscriptionService(repository, provider);
    }

    private static KeywordSubscription row(long id, long userId, String keyword) {
        return new KeywordSubscription(id, userId, keyword, null, null, true,
                LocalDateTime.now(), LocalDateTime.now());
    }

    @Test
    @DisplayName("新增：归一化关键词、默认启用并校验分类")
    void createNormalizesAndValidatesCategory() {
        when(repository.countByUser(5L)).thenReturn(0L);
        when(repository.findByUserId(5L)).thenReturn(List.of());
        when(categories.exists(2L)).thenReturn(true);
        when(repository.insert(5L, "高数 教材", 2L, new BigDecimal("25.50"), true)).thenReturn(11L);
        when(repository.findById(11L)).thenReturn(new KeywordSubscription(11L, 5L, "高数 教材", 2L,
                new BigDecimal("25.50"), true, LocalDateTime.now(), LocalDateTime.now()));

        SubscriptionVO vo = service(categories).create(5L,
                new SubscriptionRequest("  高数　教材  ", 2L, new BigDecimal("25.50"), null));

        assertEquals(11L, vo.id());
        assertEquals("高数 教材", vo.keyword());
        assertTrue(vo.enabled());
        verify(categories).exists(2L);
    }

    @Test
    @DisplayName("新增：分类不存在返回 CATEGORY_NOT_FOUND")
    void createRejectsMissingCategory() {
        when(repository.countByUser(5L)).thenReturn(0L);
        when(repository.findByUserId(5L)).thenReturn(List.of());
        when(categories.exists(99L)).thenReturn(false);

        BizException error = assertThrows(BizException.class, () -> service(categories).create(5L,
                new SubscriptionRequest("教材", 99L, null, true)));
        assertEquals(ErrorCode.CATEGORY_NOT_FOUND, error.getErrorCode());
        verify(repository, never()).insert(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("新增：忽略大小写和全半角重复关键词")
    void createRejectsDuplicateKeyword() {
        when(repository.countByUser(5L)).thenReturn(1L);
        when(repository.findByUserId(5L)).thenReturn(List.of(row(1L, 5L, "CET4")));

        BizException error = assertThrows(BizException.class, () -> service(null).create(5L,
                new SubscriptionRequest("ｃｅｔ４", null, null, true)));
        assertEquals(ErrorCode.INVALID_INPUT, error.getErrorCode());
        assertTrue(error.getMessage().contains("已订阅"));
    }

    @Test
    @DisplayName("新增：每个用户最多 10 个关键词")
    void createRejectsEleventhSubscription() {
        when(repository.countByUser(5L)).thenReturn(10L);

        BizException error = assertThrows(BizException.class, () -> service(null).create(5L,
                new SubscriptionRequest("第11个", null, null, true)));
        assertEquals(ErrorCode.INVALID_INPUT, error.getErrorCode());
        assertTrue(error.getMessage().contains("10"));
        verify(repository, never()).insert(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    @DisplayName("新增：价格超过两位小数或为负时拒绝")
    void createRejectsInvalidPrice() {
        BizException negative = assertThrows(BizException.class, () -> service(null).create(5L,
                new SubscriptionRequest("教材", null, new BigDecimal("-1"), true)));
        assertEquals(ErrorCode.INVALID_INPUT, negative.getErrorCode());
        BizException scale = assertThrows(BizException.class, () -> service(null).create(5L,
                new SubscriptionRequest("教材", null, new BigDecimal("1.234"), true)));
        assertEquals(ErrorCode.INVALID_INPUT, scale.getErrorCode());
    }

    @Test
    @DisplayName("更新：校验归属，未传 enabled 时保持原值")
    void updateChecksOwnerAndKeepsEnabled() {
        KeywordSubscription existing = new KeywordSubscription(3L, 5L, "旧词", null, null, false,
                LocalDateTime.now(), LocalDateTime.now());
        when(repository.findById(3L)).thenReturn(existing);
        when(repository.findByUserId(5L)).thenReturn(List.of(existing));
        when(repository.update(3L, 5L, "新词", 1L, new BigDecimal("9.90"), false)).thenReturn(1);
        when(repository.findById(3L)).thenReturn(existing,
                new KeywordSubscription(3L, 5L, "新词", 1L, new BigDecimal("9.90"), false,
                        existing.createdAt(), LocalDateTime.now()));

        SubscriptionVO vo = service(null).update(5L, 3L,
                new SubscriptionRequest("新词", 1L, new BigDecimal("9.90"), null));

        assertEquals("新词", vo.keyword());
        assertFalse(vo.enabled());
        verify(repository).update(3L, 5L, "新词", 1L, new BigDecimal("9.90"), false);
    }

    @Test
    @DisplayName("更新：不能修改他人订阅；重复关键词拒绝")
    void updateRejectsOtherOwnerAndDuplicate() {
        KeywordSubscription someoneElse = row(3L, 8L, "旧词");
        when(repository.findById(3L)).thenReturn(someoneElse);
        BizException forbidden = assertThrows(BizException.class, () -> service(null).update(5L, 3L,
                new SubscriptionRequest("新词", null, null, true)));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());

        KeywordSubscription mine = row(4L, 5L, "旧词");
        when(repository.findById(4L)).thenReturn(mine);
        when(repository.findByUserId(5L)).thenReturn(List.of(mine, row(6L, 5L, "高数")));
        BizException duplicate = assertThrows(BizException.class, () -> service(null).update(5L, 4L,
                new SubscriptionRequest("高数", null, null, true)));
        assertEquals(ErrorCode.INVALID_INPUT, duplicate.getErrorCode());
    }

    @Test
    @DisplayName("删除：重复删除幂等，不能删除他人订阅")
    void deleteIsIdempotentAndChecksOwner() {
        when(repository.findById(99L)).thenReturn(null);
        service(null).delete(5L, 99L);
        verify(repository, never()).delete(anyLong(), anyLong());

        when(repository.findById(8L)).thenReturn(row(8L, 6L, "高数"));
        BizException forbidden = assertThrows(BizException.class, () -> service(null).delete(5L, 8L));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());
        verify(repository, never()).delete(eq(8L), anyLong());

        when(repository.findById(9L)).thenReturn(row(9L, 5L, "教材"));
        service(null).delete(5L, 9L);
        verify(repository).delete(9L, 5L);
    }

    @Test
    @DisplayName("列表按用户返回并映射 VO")
    void listMapsRows() {
        when(repository.findByUserId(5L)).thenReturn(new ArrayList<>(List.of(row(1L, 5L, "教材"))));
        var list = service(null).list(5L);
        assertEquals(1, list.size());
        assertEquals("教材", list.get(0).keyword());
    }
}