package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.RelatedCandidate;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** M11 相关推荐基础匹配：同分类、排除自己与拉黑卖家、失败降级。 */
class ItemRelatedServiceTest {

    private static final Long ITEM_ID = 10L;
    private static final Long VIEWER_ID = 100L;

    @SuppressWarnings("unchecked")
    private static ObjectProvider<BlockService> blockProvider(BlockService service) {
        ObjectProvider<BlockService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        return provider;
    }

    private static Item item(long id, long sellerId, long categoryId, int condition) {
        return new Item(id, sellerId, categoryId, "商品" + id, new BigDecimal("10.00"), condition,
                "描述", "on_sale", "approved", null, null, LocalDateTime.now(), LocalDateTime.now());
    }

    private static RelatedCandidate candidate(long id, long sellerId) {
        ItemCardVO card = new ItemCardVO(id, "商品" + id, new BigDecimal("9.90"), 2, null, "on_sale",
                LocalDateTime.now());
        return new RelatedCandidate(sellerId, card);
    }

    @Test
    @DisplayName("按分类与成色取候选：排除自己的商品与拉黑卖家，按顺序截断到 limit")
    void filtersOwnAndBlockedSellers() {
        ItemRepository items = mock(ItemRepository.class);
        BlockService blocks = mock(BlockService.class);
        when(items.findById(ITEM_ID)).thenReturn(item(ITEM_ID, 999L, 5L, 2));
        List<RelatedCandidate> pool = new ArrayList<>(List.of(
                candidate(11L, VIEWER_ID),
                candidate(12L, 200L),
                candidate(13L, 300L),
                candidate(14L, 400L),
                candidate(15L, 500L)));
        when(items.findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), anyInt())).thenReturn(pool);
        when(blocks.blockedRelations(eq(VIEWER_ID), any())).thenReturn(Set.of(300L));

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(blocks));
        List<ItemCardVO> result = service.related(ITEM_ID, VIEWER_ID, 2);

        assertEquals(List.of(12L, 14L), result.stream().map(ItemCardVO::id).toList());
        verify(blocks).blockedRelations(eq(VIEWER_ID), eq(Set.of(200L, 300L, 400L, 500L)));
    }

    @Test
    @DisplayName("limit 非法时回落默认值，上限 8；候选为空直接返回空列表")
    void limitNormalizedAndEmptyPool() {
        ItemRepository items = mock(ItemRepository.class);
        when(items.findById(ITEM_ID)).thenReturn(item(ITEM_ID, 999L, 5L, 2));
        when(items.findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), anyInt())).thenReturn(List.of());

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(null));
        assertTrue(service.related(ITEM_ID, VIEWER_ID, 0).isEmpty());
        assertTrue(service.related(ITEM_ID, VIEWER_ID, 100).isEmpty());
        // limit=0 → 默认 4 → pool = min(40, 4*4+4) = 20；limit=100 → 上限 8 → pool = min(40, 8*4+4) = 36
        verify(items).findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), eq(20));
        verify(items).findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), eq(36));
    }

    @Test
    @DisplayName("M13 不可用时不参与过滤，仍返回基础匹配结果")
    void worksWithoutBlockService() {
        ItemRepository items = mock(ItemRepository.class);
        when(items.findById(ITEM_ID)).thenReturn(item(ITEM_ID, 999L, 5L, 1));
        when(items.findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(1), anyInt()))
                .thenReturn(List.of(candidate(21L, 200L), candidate(22L, 300L)));

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(null));
        List<ItemCardVO> result = service.related(ITEM_ID, VIEWER_ID, 4);

        assertEquals(List.of(21L, 22L), result.stream().map(ItemCardVO::id).toList());
    }

    @Test
    @DisplayName("M13 查询抛异常时降级为空列表，不影响详情页主流程")
    void degradesWhenBlockQueryFails() {
        ItemRepository items = mock(ItemRepository.class);
        BlockService blocks = mock(BlockService.class);
        when(items.findById(ITEM_ID)).thenReturn(item(ITEM_ID, 999L, 5L, 2));
        when(items.findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), anyInt()))
                .thenReturn(List.of(candidate(21L, 200L)));
        when(blocks.blockedRelations(anyLong(), any())).thenThrow(new IllegalStateException("user_block 不存在"));

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(blocks));
        assertTrue(service.related(ITEM_ID, VIEWER_ID, 4).isEmpty());
    }

    @Test
    @DisplayName("M13 查询返回 null 视为关系未知：相关推荐降级为空，不返回未过滤候选")
    void degradesWhenBlockQueryReturnsNull() {
        ItemRepository items = mock(ItemRepository.class);
        BlockService blocks = mock(BlockService.class);
        when(items.findById(ITEM_ID)).thenReturn(item(ITEM_ID, 999L, 5L, 2));
        when(items.findRelatedCandidates(eq(5L), eq(ITEM_ID), eq(2), anyInt()))
                .thenReturn(List.of(candidate(21L, 200L), candidate(22L, 300L)));
        when(blocks.blockedRelations(anyLong(), any())).thenReturn(null);

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(blocks));
        assertTrue(service.related(ITEM_ID, VIEWER_ID, 4).isEmpty());
    }

    @Test
    @DisplayName("商品不存在时抛 ITEM_NOT_FOUND，不查询候选与拉黑关系")
    void missingItemThrows() {
        ItemRepository items = mock(ItemRepository.class);
        BlockService blocks = mock(BlockService.class);
        when(items.findById(ITEM_ID)).thenReturn(null);

        ItemRelatedService service = new ItemRelatedService(items, blockProvider(blocks));
        BizException error = assertThrows(BizException.class, () -> service.related(ITEM_ID, VIEWER_ID, 4));

        assertEquals(ErrorCode.ITEM_NOT_FOUND, error.getErrorCode());
        verify(items, never()).findRelatedCandidates(any(), any(), any(), anyInt());
        verify(blocks, never()).blockedRelations(anyLong(), any());
    }
}