package com.campusmarket.m11wanted;

import com.campusmarket.common.ContentRiskPolicy;
import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m13block.service.BlockService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户侧求购帖服务：发布、编辑、展示、本人关闭、重开、联系买家与本地语义撮合。
 * 状态边界：open ↔ closed 仅本人可切换；off_shelf 由管理员处置，用户入口不能编辑、关闭或重开。
 */
@Service
public class WantedPostService {

    public static final int MAX_TITLE_LENGTH = 40;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final int MATCH_LIMIT = 5;
    private static final Logger log = LoggerFactory.getLogger(WantedPostService.class);

    private final WantedPostRepository repository;
    private final ObjectProvider<CategoryQueryPort> categories;
    private final ObjectProvider<WantedItemMatchPort> itemMatches;
    private final ObjectProvider<WantedConversationPort> conversations;
    private final ObjectProvider<BlockService> blocks;
    private final ObjectProvider<ContentRiskPolicy> riskPolicy;
    /** M13 未装配只在首次调用时告警。 */
    private final AtomicBoolean blockAbsentWarned = new AtomicBoolean();

    @Autowired
    public WantedPostService(WantedPostRepository repository,
                             ObjectProvider<CategoryQueryPort> categories,
                             ObjectProvider<WantedItemMatchPort> itemMatches,
                             ObjectProvider<WantedConversationPort> conversations,
                             ObjectProvider<BlockService> blocks,
                             ObjectProvider<ContentRiskPolicy> riskPolicy) {
        this.repository = repository;
        this.categories = categories;
        this.itemMatches = itemMatches;
        this.conversations = conversations;
        this.blocks = blocks;
        this.riskPolicy = riskPolicy;
    }

    /** 兼容既有单测与旧装配。 */
    public WantedPostService(WantedPostRepository repository,
                             ObjectProvider<CategoryQueryPort> categories,
                             ObjectProvider<WantedItemMatchPort> itemMatches,
                             ObjectProvider<WantedConversationPort> conversations,
                             ObjectProvider<BlockService> blocks) {
        this(repository, categories, itemMatches, conversations, blocks, null);
    }

    /** 兼容既有单测。 */
    public WantedPostService(WantedPostRepository repository, ObjectProvider<CategoryQueryPort> categories) {
        this(repository, categories, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<WantedPostVO> listOpen() {
        return repository.listOpen().stream().map(this::toVO).toList();
    }

    /** 求购广场分页（SRS 6.2）：页码从 1 开始，页大小 1~50，越界自动收敛。 */
    @Transactional(readOnly = true)
    public PageResult<WantedPostVO> listOpenPage(int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        long total = repository.countOpen();
        int offset = Math.toIntExact(Math.min((long) (safePage - 1) * safeSize, Integer.MAX_VALUE));
        List<WantedPostVO> items = repository.listOpen(safeSize, offset).stream().map(this::toVO).toList();
        return PageResult.of(items, total, safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public List<WantedPostVO> listMine(Long userId) {
        return repository.listByBuyer(userId).stream().map(this::toVO).toList();
    }

    @Transactional(readOnly = true)
    public WantedPostVO detail(Long id) {
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO create(Long userId, WantedPostRequest request) {
        Normalized normalized = validate(request);
        ensureContentAllowed(normalized.title(), normalized.description());
        ensureCategoryExists(normalized.categoryId());
        long id = repository.insert(userId, normalized.categoryId(), normalized.conditionExpectation(),
                normalized.title(), normalized.maxPrice(), normalized.description());
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO update(Long userId, Long id, WantedPostRequest request) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能编辑");
        }
        Normalized normalized = validate(request);
        ensureContentAllowed(normalized.title(), normalized.description());
        ensureCategoryExists(normalized.categoryId());
        int updated = repository.updateContent(id, userId, normalized.categoryId(),
                normalized.conditionExpectation(), normalized.title(), normalized.maxPrice(), normalized.description());
        if (updated == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO close(Long userId, Long id) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能关闭");
        }
        if (WantedPost.STATUS_CLOSED.equals(existing.status())) {
            return toVO(existing);
        }
        if (repository.closeByOwner(id, userId) == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    /**
     * 用户重开仅允许本人 closed → open。
     * 管理员处置后的 off_shelf 不会被条件更新命中，并明确返回 409 状态冲突。
     */
    @Transactional
    public WantedPostVO reopen(Long userId, Long id) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能重新开启");
        }
        if (WantedPost.STATUS_OPEN.equals(existing.status())) {
            return toVO(existing);
        }
        if (repository.reopenByOwner(id, userId) == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    /** 求购详情 Top 5 在售商品撮合：本地分类 + 关键词/同义词评分，过滤求购人本人商品与双向拉黑卖家。 */
    @Transactional(readOnly = true)
    public List<ItemCardVO> matches(Long id, Long viewerId) {
        WantedPost post = requireById(id);
        if (!WantedPost.STATUS_OPEN.equals(post.status())) {
            return List.of();
        }
        WantedItemMatchPort port = itemMatches == null ? null : itemMatches.getIfAvailable();
        if (port == null) {
            return List.of();
        }
        List<WantedItemMatchPort.ItemMatch> candidates;
        try {
            candidates = port.findOnSaleItems(300);
        } catch (RuntimeException failure) {
            return List.of();
        }
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<WantedItemMatchPort.ItemMatch> eligible = candidates.stream()
                .filter(item -> item != null && item.id() != null && item.sellerId() != null)
                .filter(item -> !item.sellerId().equals(post.buyerId()))
                .filter(item -> viewerId == null || !item.sellerId().equals(viewerId))
                .toList();
        Set<Long> blocked = blockedUsers(post.buyerId(),
                eligible.stream().map(WantedItemMatchPort.ItemMatch::sellerId).toList());
        if (blocked == null) {
            return List.of();
        }
        return eligible.stream()
                .filter(item -> !blocked.contains(item.sellerId()))
                .map(item -> new ScoredItem(item, WantedMatchScorer.scoreItem(post, item)))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingInt(ScoredItem::score).reversed()
                        .thenComparing(scored -> scored.item().createdAt(),
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(scored -> scored.item().id(), Comparator.reverseOrder()))
                .limit(MATCH_LIMIT)
                .map(scored -> toCard(scored.item()))
                .toList();
    }

    /**
     * 卖家发布新商品时推荐匹配求购需求：本地分类 + 关键词/同义词 + 预算与成色期望评分，
     * 过滤卖家自己的求购帖与双向拉黑买家。
     */
    @Transactional(readOnly = true)
    public List<WantedPostVO> recommendForItem(Long sellerId, Long categoryId, String title,
                                               String description, BigDecimal price, Integer condition) {
        if (sellerId == null) {
            return List.of();
        }
        List<WantedPost> openPosts = repository.listOpen().stream()
                .filter(post -> post != null && !post.buyerId().equals(sellerId))
                .toList();
        if (openPosts.isEmpty()) {
            return List.of();
        }
        Set<Long> blocked = blockedUsers(sellerId,
                openPosts.stream().map(WantedPost::buyerId).toList());
        if (blocked == null) {
            return List.of();
        }
        return openPosts.stream()
                .filter(post -> !blocked.contains(post.buyerId()))
                .map(post -> new ScoredWanted(post,
                        WantedMatchScorer.scoreWanted(post, categoryId, title, description, price, condition)))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.comparingInt(ScoredWanted::score).reversed()
                        .thenComparing(scored -> scored.post().createdAt(),
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(scored -> scored.post().id(), Comparator.reverseOrder()))
                .limit(MATCH_LIMIT)
                .map(scored -> toVO(scored.post()))
                .toList();
    }

    /** 我有闲置，联系买家：校验帖子可联系后通过 M05 端口创建/复用站内会话。 */
    @Transactional
    public WantedContactVO contactBuyer(Long userId, Long id) {
        WantedPost post = requireById(id);
        if (!WantedPost.STATUS_OPEN.equals(post.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已关闭或下架，暂不可联系");
        }
        if (post.buyerId().equals(userId)) {
            throw new BizException(ErrorCode.INVALID_INPUT, "不能联系自己的求购帖");
        }
        WantedConversationPort port = conversations == null ? null : conversations.getIfAvailable();
        if (port == null) {
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "站内消息服务暂不可用，请稍后重试");
        }
        long conversationId = port.contactBuyer(post.id(), post.buyerId(), post.title());
        return new WantedContactVO(conversationId);
    }

    private Set<Long> blockedUsers(Long actor, List<Long> targetIds) {
        BlockService blockService = blocks == null ? null : blocks.getIfAvailable();
        if (blockService == null) {
            if (blockAbsentWarned.compareAndSet(false, true)) {
                log.warn("M13 拉黑服务未装配：本次求购撮合不做拉黑过滤（该部署不含 M13）");
            }
            return Set.of();
        }
        try {
            Set<Long> related = blockService.blockedRelations(actor, targetIds);
            if (related == null) {
                log.warn("M13 拉黑关系返回 null，无法确认过滤范围，求购撮合降级为空");
                return null;
            }
            return related;
        } catch (RuntimeException failure) {
            // 拉黑服务异常时按 fail-closed 处理，不展示可能违规的撮合结果
            log.warn("M13 拉黑关系查询失败，求购撮合降级为空: {}", failure.getClass().getSimpleName());
            return null;
        }
    }

    private ItemCardVO toCard(WantedItemMatchPort.ItemMatch item) {
        return new ItemCardVO(item.id(), item.title(), item.price(), item.condition(),
                item.coverUrl(), "on_sale", item.createdAt());
    }

    /** BR-P2-11-01：求购与商品同口径，先做本地硬拦截（站外联系方式、违禁词），不阻塞主链路。 */
    private void ensureContentAllowed(String title, String description) {
        ContentRiskPolicy policy = riskPolicy == null ? null : riskPolicy.getIfAvailable();
        if (policy == null) {
            return;
        }
        ContentRiskPolicy.Result result;
        try {
            result = policy.assess(title + "\n" + description);
        } catch (RuntimeException failure) {
            return;
        }
        if (result != null && result.hardBlocked()) {
            throw new BizException(ErrorCode.INVALID_INPUT,
                    "求购信息含站外联系方式或违规内容，请修改后再发布");
        }
    }

    private WantedPost lockOwned(Long userId, Long id) {
        WantedPost existing = repository.findByIdForUpdate(id);
        if (existing == null) {
            throw new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        if (!existing.buyerId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能操作本人发布的求购帖");
        }
        return existing;
    }

    private WantedPost requireById(Long id) {
        WantedPost post = repository.findById(id);
        if (post == null) {
            throw new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        return post;
    }

    private BizException conflictAfterFailedUpdate(Long id) {
        WantedPost latest = repository.findById(id);
        if (latest == null) {
            return new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        if (WantedPost.STATUS_OFF_SHELF.equals(latest.status())) {
            return new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能重新开启");
        }
        return new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖状态已变化，请刷新后重试");
    }

    private void ensureCategoryExists(Long categoryId) {
        CategoryQueryPort port = categories.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            if (!port.exists(categoryId)) {
                throw new BizException(ErrorCode.CATEGORY_NOT_FOUND, "分类不存在");
            }
        } catch (BizException notFound) {
            throw notFound;
        } catch (RuntimeException failure) {
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验分类，请稍后重试");
        }
    }

    private Normalized validate(WantedPostRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购参数不能为空");
        }
        String title = request.title() == null ? "" : request.title().trim();
        if (title.length() < 2 || title.length() > MAX_TITLE_LENGTH) {
            throw new BizException(ErrorCode.INVALID_INPUT, "标题需 2 至 " + MAX_TITLE_LENGTH + " 个字符");
        }
        Long categoryId = request.categoryId();
        if (categoryId == null || categoryId < 1) {
            throw new BizException(ErrorCode.INVALID_INPUT, "分类 ID 必须为正整数");
        }
        Integer conditionExpectation = request.conditionExpectation();
        if (conditionExpectation != null && (conditionExpectation < 1 || conditionExpectation > 4)) {
            throw new BizException(ErrorCode.INVALID_INPUT, "成色期望取值为 1~4");
        }
        BigDecimal maxPrice = request.maxPrice();
        if (maxPrice == null) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格不能为空");
        }
        if (maxPrice.signum() < 0 || maxPrice.compareTo(MAX_PRICE) > 0) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格超出允许范围");
        }
        if (maxPrice.stripTrailingZeros().scale() > 2) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格最多两位小数");
        }
        String description = request.description() == null ? "" : request.description().trim();
        if (description.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购描述不能为空");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购描述不得超过 " + MAX_DESCRIPTION_LENGTH + " 字");
        }
        return new Normalized(title, categoryId, conditionExpectation, maxPrice, description);
    }

    private WantedPostVO toVO(WantedPost post) {
        return new WantedPostVO(post.id(), post.buyerId(), post.categoryId(), findCategoryName(post.categoryId()),
                post.conditionExpectation(), post.title(), post.maxPrice(), post.description(), post.status(),
                post.createdAt(), post.updatedAt());
    }

    private String findCategoryName(Long categoryId) {
        CategoryQueryPort port = categories.getIfAvailable();
        if (port == null) {
            return null;
        }
        try {
            return port.findName(categoryId);
        } catch (RuntimeException failure) {
            return null;
        }
    }

    private record Normalized(String title, Long categoryId, Integer conditionExpectation,
                              BigDecimal maxPrice, String description) {
    }

    private record ScoredItem(WantedItemMatchPort.ItemMatch item, int score) {
    }

    private record ScoredWanted(WantedPost post, int score) {
    }
}