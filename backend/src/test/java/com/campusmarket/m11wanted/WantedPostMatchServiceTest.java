package com.campusmarket.m11wanted;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** M11 求购撮合与联系买家单元测试：本地匹配、过滤本人/拉黑、会话边界。 */
class WantedPostMatchServiceTest {

    private final WantedPostRepository repository = mock(WantedPostRepository.class);
    private final WantedItemMatchPort itemPort = mock(WantedItemMatchPort.class);
    private final WantedConversationPort conversationPort = mock(WantedConversationPort.class);
    private final BlockService blocks = mock(BlockService.class);
    private WantedPostService service;

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @BeforeEach
    void setUp() {
        service = new WantedPostService(repository, provider(null),
                provider(itemPort), provider(conversationPort), provider(blocks));
    }

    private static WantedPost post(long id, long buyerId, long categoryId, String status) {
        return new WantedPost(id, buyerId, categoryId, 2, "求购高数教材", new BigDecimal("30.00"),
                "九成新以上，可面交", status, LocalDateTime.now(), LocalDateTime.now());
    }

    private static WantedItemMatchPort.ItemMatch item(long id, long sellerId, long categoryId,
                                                      String title, String price, int condition) {
        return new WantedItemMatchPort.ItemMatch(id, sellerId, categoryId, title, "正版教材",
                new BigDecimal(price), condition, LocalDateTime.now(), "/uploads/cover.jpg");
    }

    @Test
    @DisplayName("求购详情撮合：Top5 排除本人商品与双向拉黑卖家，按匹配分排序")
    void matchesExcludeOwnAndBlockedSellers() {
        when(repository.findById(9L)).thenReturn(post(9L, 82L, 1L, WantedPost.STATUS_OPEN));
        when(itemPort.findOnSaleItems(300)).thenReturn(List.of(
                item(1L, 82L, 1L, "高数教材 九成新", "25.00", 2),
                item(2L, 90L, 1L, "高数教材 正版", "22.00", 2),
                item(3L, 91L, 1L, "高数教材 划重点", "20.00", 3),
                item(4L, 92L, 2L, "护眼台灯", "35.00", 2)));
        when(blocks.blockedRelations(eq(82L), anyList())).thenReturn(Set.of(91L));

        List<ItemCardVO> result = service.matches(9L, 83L);

        assertEquals(List.of(2L), result.stream().map(ItemCardVO::id).toList());
        assertEquals("/uploads/cover.jpg", result.get(0).coverUrl());
    }

    @Test
    @DisplayName("拉黑关系查询异常时撮合 fail-closed，不返回未过滤结果")
    void matchesFailClosedWhenBlockQueryFails() {
        when(repository.findById(9L)).thenReturn(post(9L, 82L, 1L, WantedPost.STATUS_OPEN));
        when(itemPort.findOnSaleItems(300)).thenReturn(List.of(item(2L, 90L, 1L, "高数教材", "22.00", 2)));
        when(blocks.blockedRelations(eq(82L), anyList())).thenThrow(new IllegalStateException("db down"));

        assertTrue(service.matches(9L, 83L).isEmpty());
    }

    @Test
    @DisplayName("拉黑关系返回 null 视为关系未知：撮合 fail-closed，不返回未过滤结果")
    void matchesFailClosedWhenBlockQueryReturnsNull() {
        when(repository.findById(9L)).thenReturn(post(9L, 82L, 1L, WantedPost.STATUS_OPEN));
        when(itemPort.findOnSaleItems(300)).thenReturn(List.of(item(2L, 90L, 1L, "高数教材", "22.00", 2)));
        when(blocks.blockedRelations(eq(82L), anyList())).thenReturn(null);

        assertTrue(service.matches(9L, 83L).isEmpty());
    }

    @Test
    @DisplayName("卖家发布商品推荐匹配求购：过滤本人求购帖与拉黑买家")
    void recommendForItemFiltersSelfAndBlockedBuyers() {
        WantedPost mine = post(11L, 82L, 1L, WantedPost.STATUS_OPEN);
        WantedPost blocked = post(12L, 83L, 1L, WantedPost.STATUS_OPEN);
        WantedPost good = post(13L, 84L, 1L, WantedPost.STATUS_OPEN);
        WantedPost otherCategory = post(14L, 85L, 2L, WantedPost.STATUS_OPEN);
        otherCategory = new WantedPost(14L, 85L, 2L, 2, "求购蓝牙耳机", new BigDecimal("30.00"),
                "九成新以上，可面交", WantedPost.STATUS_OPEN, LocalDateTime.now(), LocalDateTime.now());
        when(repository.listOpen()).thenReturn(List.of(mine, blocked, good, otherCategory));
        when(blocks.blockedRelations(eq(82L), anyList())).thenReturn(Set.of(83L));

        List<WantedPostVO> result = service.recommendForItem(82L, 1L, "高数下册教材",
                "九成新，正版", new BigDecimal("25.00"), 2);

        assertEquals(List.of(13L), result.stream().map(WantedPostVO::id).toList());
    }

    @Test
    @DisplayName("联系买家：open 帖子创建会话，closed 或本人帖子被拒绝")
    void contactBuyerBoundaries() {
        when(repository.findById(9L)).thenReturn(post(9L, 82L, 1L, WantedPost.STATUS_OPEN));
        when(conversationPort.contactBuyer(9L, 82L, "求购高数教材")).thenReturn(55L);

        // 调用时 service 使用了 mock provider 的 conversationPort；重新用当前 mock 构造以验证参数
        assertEquals(55L, service.contactBuyer(83L, 9L).conversationId());

        when(repository.findById(10L)).thenReturn(post(10L, 82L, 1L, WantedPost.STATUS_CLOSED));
        assertEquals(com.campusmarket.m02item.support.ErrorCode.WANTED_POST_STATE_CONFLICT,
                assertThrows(com.campusmarket.m02item.support.BizException.class,
                        () -> service.contactBuyer(83L, 10L)).getErrorCode());

        assertEquals(com.campusmarket.m02item.support.ErrorCode.INVALID_INPUT,
                assertThrows(com.campusmarket.m02item.support.BizException.class,
                        () -> service.contactBuyer(82L, 9L)).getErrorCode());
    }
}