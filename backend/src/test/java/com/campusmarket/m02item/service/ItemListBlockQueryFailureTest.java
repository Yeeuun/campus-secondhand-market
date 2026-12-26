package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemQuery;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m13block.service.BlockService;
import java.util.Collections;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SRS V2.11 M13 可见性：拉黑关系查询失败时不允许回退成「未过滤结果」。
 * <p>
 * 列表与检索共用 {@link ItemService#list(ItemQuery, Long)}，过滤条件是列表可见性的唯一依据；
 * 一旦拉黑查询抛错却仍返回全量商品，就等于在故障时把互相拉黑的双方重新暴露给对方，
 * 因此这里要求异常向上冒泡（接口 5xx），而不是降级成不过滤。
 */
class ItemListBlockQueryFailureTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final Environment environment = mock(Environment.class);

    @BeforeEach
    void prepare() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
    }

    @Test
    @DisplayName("拉黑查询抛异常时列表直接失败，不返回未过滤商品")
    void listFailsWhenBlockQueryThrows() {
        BlockService blocks = mock(BlockService.class);
        when(blocks.relatedUserIds(anyLong()))
                .thenThrow(new IllegalStateException("m13 user_block 查询失败"));
        ItemService service = service(blocks);

        assertThrows(IllegalStateException.class, () -> service.list(query(), 9L));

        verify(items, never()).count(any(ItemQuery.class), any());
        verify(items, never()).findCards(any(ItemQuery.class), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("关键词检索同样不吞掉拉黑查询异常")
    void searchFailsWhenBlockQueryThrows() {
        BlockService blocks = mock(BlockService.class);
        when(blocks.relatedUserIds(anyLong()))
                .thenThrow(new IllegalStateException("m13 user_block 查询失败"));
        ItemService service = service(blocks);
        ItemQuery query = query();
        query.setKeyword("高数");

        assertThrows(IllegalStateException.class, () -> service.list(query, 9L));

        verify(items, never()).count(any(ItemQuery.class), any());
    }

    @Test
    @DisplayName("拉黑查询正常时把排除集合原样交给 count 与分页查询")
    void filteredIdsPassedToBothCountAndPage() {
        BlockService blocks = mock(BlockService.class);
        Set<Long> excluded = Set.of(3L, 4L);
        when(blocks.relatedUserIds(9L)).thenReturn(excluded);
        when(items.count(any(ItemQuery.class), eq(excluded))).thenReturn(0L);
        ItemService service = service(blocks);

        assertEquals(0, service.list(query(), 9L).total());

        verify(items).count(any(ItemQuery.class), eq(excluded));
        verify(items, never()).findCards(any(ItemQuery.class), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("M13 未装配时保持原可见性，排除集合为空（既有降级约定，需与正式集成装配一并评审）")
    void absentBlockServiceKeepsPreviousVisibility() {
        when(items.count(any(ItemQuery.class), eq(Collections.emptySet()))).thenReturn(0L);
        ItemService service = service(null);

        assertEquals(0, service.list(query(), 9L).total());

        verify(items).count(any(ItemQuery.class), eq(Collections.emptySet()));
    }

    private ItemService service(BlockService blocks) {
        return new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                mock(SubscriptionMatchPort.class), mock(SubscriptionNotificationPort.class),
                provider(blocks), environment);
    }

    private static ItemQuery query() {
        ItemQuery query = new ItemQuery();
        query.setPage(1);
        query.setPageSize(12);
        return query;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}