package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.MatchCandidate;
import com.campusmarket.m13block.service.BlockService;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * V2.6 FR-P2-12-03 首页“猜你喜欢”本地推荐：
 * 结合登录用户近期浏览（前端本地记录传入）、收藏（M03 端口）与检索关键词/分类偏好，
 * 同分类/关键词加权排序，过滤本人商品与双向拉黑卖家；无行为或异常时回退最新在售商品。
 */
@Service
public class ItemRecommendationService {

    private static final int DEFAULT_LIMIT = 8;
    private static final int MAX_LIMIT = 20;
    private static final int POOL_LIMIT = 100;
    private static final Set<String> STOP = Set.of(
            "求购", "二手", "闲置", "成色", "面交", "全新", "几乎", "轻微", "使用", "痕迹", "明显");

    private static final Logger log = LoggerFactory.getLogger(ItemRecommendationService.class);

    private final ItemRepository itemRepository;
    private final ObjectProvider<FavoriteQueryPort> favorites;
    private final ObjectProvider<BlockService> blocks;
    /** M13 未装配只在首次调用时告警，避免首页轮询刷日志。 */
    private final AtomicBoolean blockAbsentWarned = new AtomicBoolean();

    public ItemRecommendationService(ItemRepository itemRepository,
                                     ObjectProvider<FavoriteQueryPort> favorites,
                                     ObjectProvider<BlockService> blocks) {
        this.itemRepository = itemRepository;
        this.favorites = favorites;
        this.blocks = blocks;
    }

    public List<ItemCardVO> recommend(Long viewerId, int limit, List<Long> recentItemIds,
                                      String keyword, Long categoryId) {
        int size = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<Long> prefIds = preferenceItemIds(viewerId, recentItemIds);
        List<MatchCandidate> prefItems = prefIds.isEmpty()
                ? List.of()
                : safeCandidatesByIds(prefIds);
        Map<Long, Integer> categoryWeights = new HashMap<>();
        Set<String> prefTokens = new LinkedHashSet<>();
        for (MatchCandidate item : prefItems) {
            if (item == null) {
                continue;
            }
            if (item.categoryId() != null) {
                categoryWeights.merge(item.categoryId(), 1, Integer::sum);
            }
            // 只取标题词做偏好，避免描述中的通用词造成误匹配
            prefTokens.addAll(tokens(item.title()));
        }
        Set<String> keywordTokens = tokens(keyword);
        boolean hasPreference = !prefTokens.isEmpty() || !keywordTokens.isEmpty()
                || categoryId != null || !categoryWeights.isEmpty();

        List<MatchCandidate> pool = safeOnSalePool();
        if (pool.isEmpty()) {
            return List.of();
        }
        Set<Long> excludedIds = new LinkedHashSet<>(prefIds);
        List<MatchCandidate> eligible = pool.stream()
                .filter(item -> item != null && item.id() != null && item.sellerId() != null)
                .filter(item -> viewerId == null || !item.sellerId().equals(viewerId))
                .filter(item -> !excludedIds.contains(item.id()))
                .toList();
        if (eligible.isEmpty()) {
            return List.of();
        }
        Set<Long> blocked = blockedSellers(viewerId,
                eligible.stream().map(MatchCandidate::sellerId).toList());
        if (blocked == null) {
            return List.of();
        }
        List<MatchCandidate> filtered = eligible.stream()
                .filter(item -> !blocked.contains(item.sellerId()))
                .toList();
        if (filtered.isEmpty()) {
            return List.of();
        }
        if (!hasPreference) {
            return fallback(filtered, size);
        }
        List<Scored> scored = new ArrayList<>();
        for (MatchCandidate item : filtered) {
            List<String> itemTokens = new ArrayList<>(tokens(item.title()));
            int score = 0;
            if (categoryId != null && categoryId.equals(item.categoryId())) {
                score += 35;
            }
            Integer weight = categoryWeights.get(item.categoryId());
            if (weight != null) {
                score += Math.min(30, weight * 15);
            }
            int prefHits = countHits(prefTokens, itemTokens);
            score += Math.min(40, prefHits * 8);
            int keywordHits = countHits(keywordTokens, itemTokens);
            score += Math.min(30, keywordHits * 10);
            if (score > 0) {
                scored.add(new Scored(item, score));
            }
        }
        if (scored.isEmpty()) {
            // 偏好与在售池无交集时回退热门/最新在售商品，避免首页推荐区空白
            return fallback(filtered, size);
        }
        return scored.stream()
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparing(scoredItem -> scoredItem.item().createdAt(),
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(scoredItem -> scoredItem.item().id(), Comparator.reverseOrder()))
                .limit(size)
                .map(scoredItem -> toCard(scoredItem.item()))
                .toList();
    }

    /**
     * 无个性化结果时的回退：先按全站收藏热度（热门），热度相同或热度不可用时按发布时间倒序。
     * 已在 filtered 阶段过滤本人商品与双向拉黑卖家，回退不会再引入未过滤数据。
     */
    private List<ItemCardVO> fallback(List<MatchCandidate> filtered, int size) {
        Map<Long, Integer> ranks = popularityRanks();
        return filtered.stream()
                .sorted(Comparator.comparingInt((MatchCandidate item) ->
                                ranks.getOrDefault(item.id(), Integer.MAX_VALUE))
                        .thenComparing(MatchCandidate::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(MatchCandidate::id, Comparator.reverseOrder()))
                .limit(size)
                .map(this::toCard)
                .toList();
    }

    /** 商品 ID -> 热度名次（0 最热）；收藏服务缺失或异常时返回空表，回退为纯时间序。 */
    private Map<Long, Integer> popularityRanks() {
        FavoriteQueryPort port = favorites == null ? null : favorites.getIfAvailable();
        if (port == null) {
            return Map.of();
        }
        List<Long> popularIds;
        try {
            popularIds = port.findPopularItemIds(POOL_LIMIT);
        } catch (RuntimeException failure) {
            return Map.of();
        }
        if (popularIds == null || popularIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> ranks = new HashMap<>();
        for (Long id : popularIds) {
            if (id != null && !ranks.containsKey(id)) {
                ranks.put(id, ranks.size());
            }
        }
        return ranks;
    }

    private List<Long> preferenceItemIds(Long viewerId, List<Long> recentItemIds) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (viewerId != null) {
            FavoriteQueryPort port = favorites == null ? null : favorites.getIfAvailable();
            if (port != null) {
                try {
                    List<Long> favoriteIds = port.findFavoriteItemIds(viewerId);
                    if (favoriteIds != null) {
                        ids.addAll(favoriteIds);
                    }
                } catch (RuntimeException ignored) {
                    // 收藏服务异常不影响首页推荐回退
                }
            }
        }
        if (recentItemIds != null) {
            ids.addAll(recentItemIds);
        }
        return ids.stream().filter(id -> id != null && id > 0).limit(20).toList();
    }

    private List<MatchCandidate> safeCandidatesByIds(List<Long> ids) {
        try {
            List<MatchCandidate> rows = itemRepository.findMatchCandidatesByIds(ids);
            return rows == null ? List.of() : rows;
        } catch (RuntimeException failure) {
            return List.of();
        }
    }

    private List<MatchCandidate> safeOnSalePool() {
        try {
            List<MatchCandidate> rows = itemRepository.findOnSaleMatchCandidates(POOL_LIMIT);
            return rows == null ? List.of() : rows;
        } catch (RuntimeException failure) {
            return List.of();
        }
    }

    /**
     * 返回拉黑卖家集合。
     *
     * <p>三种不可确认的情况分开处理：M13 未装配时平台不存在拉黑数据，按“无拉黑关系”处理并告警一次
     * （main、integration/ab、integration/abc 等分支不含 M13，否则首页推荐会被整块清空）；
     * 查询抛异常或返回 null 属于关系未知，按 fail-closed 返回 null，由调用方给出空推荐，
     * 不把未经拉黑过滤的商品推给用户。</p>
     */
    private Set<Long> blockedSellers(Long viewerId, List<Long> sellerIds) {
        if (viewerId == null) {
            return Set.of();
        }
        BlockService blockService = blocks == null ? null : blocks.getIfAvailable();
        if (blockService == null) {
            if (blockAbsentWarned.compareAndSet(false, true)) {
                log.warn("M13 拉黑服务未装配：本次推荐不做拉黑过滤（该部署不含 M13）");
            }
            return Set.of();
        }
        try {
            Set<Long> related = blockService.blockedRelations(viewerId, sellerIds);
            if (related == null) {
                log.warn("M13 拉黑关系返回 null，无法确认过滤范围，推荐降级为空列表");
                return null;
            }
            return related;
        } catch (RuntimeException failure) {
            // 拉黑关系无法确认时 fail-closed，不返回未经过滤的推荐
            log.warn("M13 拉黑关系查询失败，推荐降级为空列表: {}", failure.getClass().getSimpleName());
            return null;
        }
    }

    private ItemCardVO toCard(MatchCandidate item) {
        return new ItemCardVO(item.id(), item.title(), item.price(), item.condition(),
                item.coverUrl(), "on_sale", item.createdAt());
    }

    private static int countHits(Set<String> wanted, List<String> tokens) {
        int hits = 0;
        for (String token : tokens) {
            if (wanted.contains(token)) {
                hits++;
            }
        }
        return hits;
    }

    static Set<String> tokens(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : normalized.split("[^\\p{IsHan}a-z0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            boolean onlyHan = part.codePoints()
                    .allMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN);
            if (onlyHan) {
                if (part.length() == 1) {
                    tokens.add(part);
                } else {
                    for (int i = 0; i + 1 < part.length(); i++) {
                        String bigram = part.substring(i, i + 2);
                        if (!STOP.contains(bigram)) {
                            tokens.add(bigram);
                        }
                    }
                }
            } else {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private record Scored(MatchCandidate item, int score) {
    }
}