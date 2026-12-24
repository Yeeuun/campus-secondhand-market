package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.MatchCandidate;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** M12 猜你喜欢本地推荐：偏好加权、过滤本人/拉黑、无行为与异常回退。 */
class ItemRecommendationServiceTest {

    private final ItemRepository repository = mock(ItemRepository.class);
    private final FavoriteQueryPort favorites = mock(FavoriteQueryPort.class);
    private final BlockService blocks = mock(BlockService.class);

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private static MatchCandidate item(long id, long sellerId, long categoryId, String title) {
        return new MatchCandidate(id, sellerId, categoryId, title, "描述", new BigDecimal("20.00"), 2,
                LocalDateTime.now(), null);
    }

    @Test
    @DisplayName("结合收藏与近期浏览：优先同类/关键词，排除本人、拉黑与已看商品")
    void ranksByPreferenceAndFiltersOwnBlockedSeen() {
        when(favorites.findFavoriteItemIds(1L)).thenReturn(List.of(100L));
        when(repository.findMatchCandidatesByIds(List.of(100L, 101L)))
                .thenReturn(List.of(item(100L, 9L, 1L, "高数教材 九成新"),
                        item(101L, 9L, 1L, "高数下册 同济版")));
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(
                item(200L, 1L, 1L, "高数教材 本人商品"),
                item(201L, 2L, 1L, "高数教材 考研版"),
                item(202L, 3L, 2L, "蓝牙耳机"),
                item(203L, 4L, 1L, "高数教材 拉黑卖家"),
                item(100L, 9L, 1L, "高数教材 已收藏")));
        when(blocks.blockedRelations(eq(1L), any())).thenReturn(Set.of(4L));

        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(favorites), provider(blocks));
        List<ItemCardVO> result = service.recommend(1L, 8, List.of(101L), "", null);

        assertEquals(List.of(201L), result.stream().map(ItemCardVO::id).toList());
    }

    @Test
    @DisplayName("无行为偏好时回退最新在售，仍过滤本人商品与拉黑卖家")
    void fallsBackToLatestWhenNoPreference() {
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(
                item(301L, 1L, 1L, "本人商品"),
                item(302L, 2L, 1L, "台灯"),
                item(303L, 4L, 1L, "被拉黑商品")));
        when(blocks.blockedRelations(eq(1L), any())).thenReturn(Set.of(4L));

        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(null), provider(blocks));
        List<ItemCardVO> result = service.recommend(1L, 8, null, null, null);

        assertEquals(List.of(302L), result.stream().map(ItemCardVO::id).toList());
    }

    @Test
    @DisplayName("无偏好回退先按收藏热度（热门），热度缺失或异常时退回最新在售")
    void fallbackPrefersPopularThenLatest() {
        LocalDateTime now = LocalDateTime.now();
        MatchCandidate popular = new MatchCandidate(503L, 5L, 1L, "热门台灯", "描述",
                new BigDecimal("20.00"), 2, now.minusDays(6), null);
        MatchCandidate second = new MatchCandidate(504L, 6L, 1L, "次热门台灯", "描述",
                new BigDecimal("20.00"), 2, now.minusDays(9), null);
        MatchCandidate cold = new MatchCandidate(505L, 7L, 1L, "冷门台灯", "描述",
                new BigDecimal("20.00"), 2, now.minusDays(1), null);
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(cold, popular, second));
        when(favorites.findPopularItemIds(anyInt())).thenReturn(List.of(503L, 504L));
        when(blocks.blockedRelations(eq(1L), any())).thenReturn(Set.of());

        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(favorites), provider(blocks));
        List<Long> ranked = service.recommend(1L, 3, null, null, null).stream()
                .map(ItemCardVO::id).toList();
        assertEquals(List.of(503L, 504L, 505L), ranked);

        // 收藏服务异常：热度不可用，退回按发布时间倒序（最新优先）
        when(favorites.findPopularItemIds(anyInt())).thenThrow(new IllegalStateException("favorite down"));
        ItemRecommendationService degraded = new ItemRecommendationService(repository,
                provider(favorites), provider(blocks));
        List<Long> byTime = degraded.recommend(1L, 3, null, null, null).stream()
                .map(ItemCardVO::id).toList();
        assertEquals(List.of(505L, 503L, 504L), byTime);
    }

    @Test
    @DisplayName("拉黑服务异常或候选查询异常时安全返回空列表")
    void degradesSafely() {
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(item(302L, 2L, 1L, "台灯")));
        when(blocks.blockedRelations(eq(1L), any())).thenThrow(new IllegalStateException("db down"));
        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(null), provider(blocks));
        assertTrue(service.recommend(1L, 8, null, null, null).isEmpty());

        when(repository.findOnSaleMatchCandidates(anyInt())).thenThrow(new IllegalStateException("db down"));
        ItemRecommendationService repoDown = new ItemRecommendationService(repository,
                provider(null), provider(null));
        assertTrue(repoDown.recommend(1L, 8, null, null, null).isEmpty());
    }

    @Test
    @DisplayName("拉黑查询返回 null 视为关系未知：fail-closed 返回空推荐，不放未过滤商品")
    void nullBlockResultFailsClosed() {
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(
                item(401L, 2L, 1L, "台灯"),
                item(402L, 3L, 1L, "耳机")));
        BlockService unknown = mock(BlockService.class);
        when(unknown.blockedRelations(eq(1L), any())).thenReturn(null);

        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(null), provider(unknown));

        assertTrue(service.recommend(1L, 8, null, null, null).isEmpty());
    }

    @Test
    @DisplayName("M13 未装配（main、integration/ab 等不含 M13 的分支）时仍给推荐，不清空首页")
    void missingBlockServiceStillRecommends() {
        LocalDateTime now = LocalDateTime.now();
        MatchCandidate newer = new MatchCandidate(403L, 2L, 1L, "台灯", "描述",
                new BigDecimal("20.00"), 2, now.minusDays(1), null);
        MatchCandidate older = new MatchCandidate(404L, 3L, 1L, "耳机", "描述",
                new BigDecimal("20.00"), 2, now.minusDays(2), null);
        when(repository.findOnSaleMatchCandidates(anyInt())).thenReturn(List.of(older, newer));

        ItemRecommendationService service = new ItemRecommendationService(repository,
                provider(null), provider(null));
        List<Long> ranked = service.recommend(1L, 8, null, null, null).stream()
                .map(ItemCardVO::id).toList();

        assertEquals(List.of(403L, 404L), ranked);
    }
}