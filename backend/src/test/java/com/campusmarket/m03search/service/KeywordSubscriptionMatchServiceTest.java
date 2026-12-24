package com.campusmarket.m03search.service;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m03search.entity.KeywordSubscription;
import com.campusmarket.m03search.repository.KeywordSubscriptionRepository;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 关键词订阅匹配：本地匹配、同义词兜底、事务外 m11 语义扩展、M13 双向拉黑过滤。 */
class KeywordSubscriptionMatchServiceTest {

    private final KeywordSubscriptionRepository repository = mock(KeywordSubscriptionRepository.class);
    private final AiGateway gateway = mock(AiGateway.class);
    private final BlockService blocks = mock(BlockService.class);

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private KeywordSubscriptionMatchService service(AiGateway ai, BlockService block) {
        return new KeywordSubscriptionMatchService(repository, provider(ai), provider(block));
    }

    private static KeywordSubscription sub(long id, long userId, String keyword, Long categoryId,
                                           BigDecimal maxPrice, boolean enabled) {
        return new KeywordSubscription(id, userId, keyword, categoryId, maxPrice, enabled, null, null);
    }

    @Test
    @DisplayName("本地匹配：关键词/分类/最高价/启用状态过滤，排除卖家并去重升序")
    void matchesFiltersAndSortsRecipients() {
        List<KeywordSubscription> rows = List.of(
                sub(1, 30, "教材", 1L, new BigDecimal("30.00"), true),
                sub(2, 10, "高数", null, null, true),
                sub(3, 40, "高数", 2L, null, true),          // 分类不匹配
                sub(4, 50, "高数", null, new BigDecimal("24.99"), true), // 超过最高价
                sub(5, 60, "高数", null, null, false),      // 已停用
                sub(6, 7, "高数", null, null, true),        // 卖家本人
                sub(7, 10, "高数 教材", null, null, true)); // 同一用户多个关键词只保留一次
        when(repository.findEnabledCandidates(1L, new BigDecimal("25.00"))).thenReturn(rows);

        List<Long> result = service(null, null).matchRecipientIds(7L, 1L, new BigDecimal("25.00"),
                "九成新 高数教材", "几乎全新，适合期末复习", List.of());

        assertEquals(List.of(10L, 30L), result);
    }

    @Test
    @DisplayName("本地匹配：忽略大小写与全半角，支持空格分词和扩展关键词")
    void matchesNormalizedAndExpandedKeywords() {
        when(repository.findEnabledCandidates(null, new BigDecimal("10.00"))).thenReturn(List.of(
                sub(1, 11, "ｃｅｔ４", null, null, true),
                sub(2, 12, "英语 四级", null, null, true),
                sub(3, 13, "微积分", null, null, true)));
        KeywordSubscriptionMatchService service = service(null, null);

        List<Long> result = service.matchRecipientIds(7L, null, new BigDecimal("10.00"),
                "CET4 真题", "英语四级备考", List.of("微积分", "高等数学"));

        assertEquals(List.of(11L, 12L, 13L), result);
    }

    @Test
    @DisplayName("未配置 AI 时语义扩展降级为本地同义词")
    void semanticExpansionFallsBackToLocalSynonyms() {
        when(gateway.availability("m11")).thenReturn(AiGateway.Availability.UNCONFIGURED);

        List<String> terms = service(gateway, null).semanticKeywordsOutsideTransaction(
                "高数教材", "几乎全新");

        assertTrue(terms.contains("课本"));
        assertTrue(terms.contains("高等数学"));
        verify(gateway, never()).complete(any(), any());
    }

    @Test
    @DisplayName("事务外调用 m11 模型做语义扩展，外发文本先脱敏")
    void semanticExpansionUsesM11OutsideTransaction() {
        when(gateway.availability("m11")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m11"), any(AiRequest.class)))
                .thenReturn(new AiResponse("mock-model", "{\"keywords\":[\"微积分\",\"数学书\",\"\"]}"));

        List<String> terms = service(gateway, null).semanticKeywordsOutsideTransaction(
                "高数教材", "九成新 联系微信 abc12345 手机 13812345678");

        assertTrue(terms.contains("微积分"));
        assertTrue(terms.contains("数学书"));
        assertTrue(terms.contains("课本")); // 合并本地同义词
        ArgumentCaptor<AiRequest> captor = ArgumentCaptor.forClass(AiRequest.class);
        verify(gateway).complete(eq("m11"), captor.capture());
        String sent = captor.getValue().messages().stream()
                .flatMap(message -> message.parts().stream())
                .filter(part -> part instanceof AiRequest.Text)
                .map(part -> ((AiRequest.Text) part).value())
                .reduce("", (a, b) -> a + "\n" + b);
        assertFalse(sent.contains("13812345678"));
        assertFalse(sent.contains("abc12345"));
    }

    @Test
    @DisplayName("AI 异常时降级本地同义词，不影响发布")
    void semanticExpansionFallsBackWhenAiFails() {
        when(gateway.availability("m11")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m11"), any(AiRequest.class)))
                .thenThrow(new AiException(AiException.Code.TIMEOUT));

        List<String> terms = service(gateway, null).semanticKeywordsOutsideTransaction("蓝牙耳机", "几乎全新");

        assertTrue(terms.contains("耳麦"));
        verify(gateway).complete(eq("m11"), any(AiRequest.class));
    }

    @Test
    @DisplayName("活动事务内误调用语义扩展时不接触模型，仅返回本地规则")
    void semanticExpansionNeverCallsAiInsideTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            List<String> terms = service(gateway, null).semanticKeywordsOutsideTransaction("高数教材", "");
            assertTrue(terms.contains("课本"));
            verify(gateway, never()).availability(any());
            verify(gateway, never()).complete(any(), any());
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("拉黑过滤：批量排除任一方向存在拉黑关系的收件人并保持升序")
    void excludesBlockedRecipients() {
        when(blocks.blockedRelations(eq(7L), any())).thenReturn(Set.of(3L));

        List<Long> result = service(null, blocks).excludeBlockedRecipients(7L, List.of(9L, 2L, 3L, 2L, 7L));

        assertEquals(List.of(2L, 9L), result);
        verify(blocks).blockedRelations(7L, new java.util.TreeSet<>(List.of(2L, 3L, 9L)));
    }

    @Test
    @DisplayName("拉黑服务缺失时保留候选；拉黑查询异常时本次不发送通知")
    void blockServiceMissingOrFailure() {
        assertEquals(List.of(2L, 5L),
                service(null, null).excludeBlockedRecipients(7L, List.of(5L, 2L)));

        when(blocks.blockedRelations(anyLong(), any())).thenThrow(new IllegalStateException("user_block 不可用"));
        assertTrue(service(null, blocks).excludeBlockedRecipients(7L, List.of(2L)).isEmpty());
    }

    @Test
    @DisplayName("拉黑查询返回 null 视为关系未知：本次不发送通知，不放未过滤用户")
    void nullBlockResultSendsNothing() {
        when(blocks.blockedRelations(anyLong(), any())).thenReturn(null);

        assertTrue(service(null, blocks).excludeBlockedRecipients(7L, List.of(2L, 3L)).isEmpty());
    }
}