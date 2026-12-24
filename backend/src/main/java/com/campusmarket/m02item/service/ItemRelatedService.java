package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.RelatedCandidate;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m13block.service.BlockService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * M11 相关推荐的基础匹配（不依赖模型，无行为数据时也能用）：
 * 同分类在售商品，优先成色相同，再按发布时间倒序；
 * 按 docs/M13-block-collaboration.md 用 {@link BlockService#blockedRelations} 批量排除任一方向存在拉黑关系的卖家；
 * 推荐区块只是附加信息，M13 不可用或查询失败时降级为空列表，不影响商品详情主流程。
 */
@Service
public class ItemRelatedService {

    private static final Logger log = LoggerFactory.getLogger(ItemRelatedService.class);
    private static final int DEFAULT_LIMIT = 4;
    private static final int MAX_LIMIT = 8;
    private static final int MAX_CANDIDATE_POOL = 40;

    private final ItemRepository itemRepository;
    private final ObjectProvider<BlockService> blockService;
    /** M13 未装配只在首次调用时告警。 */
    private final java.util.concurrent.atomic.AtomicBoolean blockAbsentWarned =
            new java.util.concurrent.atomic.AtomicBoolean();

    public ItemRelatedService(ItemRepository itemRepository, ObjectProvider<BlockService> blockService) {
        this.itemRepository = itemRepository;
        this.blockService = blockService;
    }

    public List<ItemCardVO> related(Long itemId, Long viewerId, int limit) {
        int size = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        Item current = itemRepository.findById(itemId);
        if (current == null) {
            throw new BizException(ErrorCode.ITEM_NOT_FOUND, "商品不存在");
        }
        int pool = Math.min(MAX_CANDIDATE_POOL, size * 4 + 4);
        List<RelatedCandidate> candidates = itemRepository.findRelatedCandidates(
                current.categoryId(), current.id(), current.condition(), pool);
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<RelatedCandidate> visible = candidates.stream()
                .filter(candidate -> viewerId == null || !viewerId.equals(candidate.sellerId()))
                .toList();
        if (visible.isEmpty()) {
            return List.of();
        }
        Set<Long> blocked = blockedSellers(viewerId, visible);
        if (blocked == null) {
            return List.of();
        }
        return visible.stream()
                .filter(candidate -> !blocked.contains(candidate.sellerId()))
                .limit(size)
                .map(RelatedCandidate::card)
                .toList();
    }

    /** 返回拉黑卖家集合；M13 未装配时为空集合（该部署没有拉黑数据）；查询失败或返回 null 时返回 null 表示整体降级。 */
    private Set<Long> blockedSellers(Long viewerId, List<RelatedCandidate> candidates) {
        BlockService service = blockService.getIfAvailable();
        if (service == null || viewerId == null) {
            if (service == null && blockAbsentWarned.compareAndSet(false, true)) {
                log.warn("M13 拉黑服务未装配：相关推荐不做拉黑过滤（该部署不含 M13）");
            }
            return Set.of();
        }
        Set<Long> sellerIds = new HashSet<>();
        for (RelatedCandidate candidate : candidates) {
            sellerIds.add(candidate.sellerId());
        }
        try {
            Set<Long> blocked = service.blockedRelations(viewerId, sellerIds);
            if (blocked == null) {
                log.warn("M13 拉黑关系返回 null，无法确认过滤范围，相关推荐降级为空");
                return null;
            }
            return blocked;
        } catch (RuntimeException failure) {
            log.warn("M13 拉黑关系查询失败，相关推荐降级为空: {}", failure.getClass().getSimpleName());
            return null;
        }
    }
}