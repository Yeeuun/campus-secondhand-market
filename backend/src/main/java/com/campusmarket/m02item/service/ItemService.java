package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.ItemDetailVO;
import com.campusmarket.m02item.dto.ItemQuery;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.entity.ItemImage;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m10audit.AiAuditIntake;
import com.campusmarket.m13block.service.BlockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * M02 商品发布与三态管理，并实现向 M03（检索）、M04（交易）、M08（审核与下架）开放的协作契约。
 * 业务规则对齐 SRS V1.0：先发后审、成色 1~4、卖家同意后才置已售、
 * 管理员强制下架不可重上、已售/下架商品详情仅相关用户可见。
 */
@Service
public class ItemService implements ItemTradePort, ItemGovernancePort, ItemAuditPort, ItemQueryPort, ItemAdminQueryPort {

    private static final Logger log = LoggerFactory.getLogger(ItemService.class);

    private static final Pattern IMAGE_URL = Pattern.compile(
            "^/uploads/[A-Za-z0-9_\\-./]+\\.(jpg|jpeg|png)$", Pattern.CASE_INSENSITIVE);

    private final ItemRepository itemRepository;
    private final ItemImageRepository itemImageRepository;
    private final ObjectProvider<CategoryQueryPort> categoryQuery;
    private final ObjectProvider<UserQueryPort> userQuery;
    private final ObjectProvider<ReviewQueryPort> reviewQuery;
    private final ObjectProvider<FavoriteQueryPort> favoriteQuery;
    private final ObjectProvider<OrderQueryPort> orderQuery;
    private final ObjectProvider<OrderClosePort> orderClose;
    private final ObjectProvider<ConversationPort> conversation;
    private final ObjectProvider<ConversationAccessPort> conversationAccess;
    private final ObjectProvider<AccountStatusPort> accountStatus;
    private final ObjectProvider<AccountLockPort> accountLock;
    private final ObjectProvider<PendingTradeQueryPort> pendingTradeQuery;
    /** M10 统一 AI 审核入口；未接入 M10 时不影响商品发布与编辑。 */
    private final ObjectProvider<AiAuditIntake> aiAudit;
    /** M03 关键词订阅匹配；发布事务内按已锁定用户结果过滤收件人。 */
    private final SubscriptionMatchPort subscriptionMatch;
    /** M11 独立个人系统通知批量入口；正式集成环境必须存在，缺失时发布失败而非静默跳过。 */
    private final SubscriptionNotificationPort subscriptionNotification;

    /** M13 拉黑关系：列表/检索按卖家整批排除；独立部署时可能缺席。 */
    private final ObjectProvider<BlockService> blockService;
    /** 独立测试模式：没有 M01 账号服务，允许账号状态查询降级为「有效」。 */
    private final boolean standaloneMode;
    /** M04 未启用时的降级告警只打一次：详情页会反复调用，避免刷屏。 */
    private final AtomicBoolean orderQueryAbsentWarned = new AtomicBoolean();
    private final AtomicBoolean orderCloseAbsentWarned = new AtomicBoolean();
    private final AtomicBoolean blockAbsentWarned = new AtomicBoolean();

    public ItemService(ItemRepository itemRepository,
                       ItemImageRepository itemImageRepository,
                       ObjectProvider<CategoryQueryPort> categoryQuery,
                       ObjectProvider<UserQueryPort> userQuery,
                       ObjectProvider<ReviewQueryPort> reviewQuery,
                       ObjectProvider<FavoriteQueryPort> favoriteQuery,
                       ObjectProvider<OrderQueryPort> orderQuery,
                       ObjectProvider<OrderClosePort> orderClose,
                       ObjectProvider<ConversationPort> conversation,
                       ObjectProvider<ConversationAccessPort> conversationAccess,
                       ObjectProvider<AccountStatusPort> accountStatus,
                       ObjectProvider<AccountLockPort> accountLock,
                       ObjectProvider<PendingTradeQueryPort> pendingTradeQuery,
                       ObjectProvider<AiAuditIntake> aiAudit,
                       SubscriptionMatchPort subscriptionMatch,
                       SubscriptionNotificationPort subscriptionNotification,
                       ObjectProvider<BlockService> blockService,
                       org.springframework.core.env.Environment environment) {
        this.itemRepository = itemRepository;
        this.itemImageRepository = itemImageRepository;
        this.categoryQuery = categoryQuery;
        this.userQuery = userQuery;
        this.reviewQuery = reviewQuery;
        this.favoriteQuery = favoriteQuery;
        this.orderQuery = orderQuery;
        this.orderClose = orderClose;
        this.conversation = conversation;
        this.conversationAccess = conversationAccess;
        this.accountStatus = accountStatus;
        this.accountLock = accountLock;
        this.pendingTradeQuery = pendingTradeQuery;
        this.aiAudit = aiAudit;
        this.subscriptionMatch = subscriptionMatch;
        this.subscriptionNotification = subscriptionNotification;
        this.blockService = blockService;
        this.standaloneMode = java.util.Arrays.asList(environment.getActiveProfiles())
                .contains("m02-standalone");
    }

    // ---------------- M02 发布与三态管理 ----------------

    /** FR-P1-02-01/02：发布即在售，同时进入审核队列（先发后审）。 */
    @Transactional
    public ItemSaveResult publish(ItemSaveRequest request, Long sellerId) {
        return doPublish(request, sellerId, Collections.emptyList());
    }

    /**
     * 供 {@link ItemPublishFacade} 在事务外完成 AI 语义扩展后调用：
     * 整个发布流程仍处于同一个发布事务内，本地关键词匹配、账号预锁、商品写入与通知写入
     * 要么一起提交，要么一起回滚。
     */
    @Transactional
    public ItemSaveResult publishWithKeywords(ItemSaveRequest request, Long sellerId,
                                              List<String> expandedKeywords) {
        return doPublish(request, sellerId, expandedKeywords);
    }

    private ItemSaveResult doPublish(ItemSaveRequest request, Long sellerId, List<String> expandedKeywords) {
        validateContent(request);
        String title = request.title().trim();
        // 事务内本地匹配候选收件人（不等待任何外部模型），随后与卖家合并统一按用户 ID 升序预锁
        List<Long> candidates = subscriptionMatch.matchRecipientIds(sellerId, request.categoryId(),
                request.price(), title, request.description(),
                expandedKeywords == null ? Collections.emptyList() : expandedKeywords);
        Set<Long> participants = new TreeSet<>();
        participants.add(sellerId);
        if (candidates != null) {
            for (Long candidate : candidates) {
                if (candidate != null && candidate > 0 && !candidate.equals(sellerId)) {
                    participants.add(candidate);
                }
            }
        }
        // 封禁提交屏障 + 全局锁顺序：在写库前按用户 ID 升序一次性锁定卖家与候选收件人
        Set<Long> activeUsers = lockActiveUsers(participants);
        if (!activeUsers.contains(sellerId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被封禁，不能发布或重新上架商品");
        }
        Set<Long> activeRecipients = new TreeSet<>();
        if (candidates != null) {
            for (Long candidate : candidates) {
                if (candidate != null && candidate > 0 && !candidate.equals(sellerId)
                        && activeUsers.contains(candidate)) {
                    activeRecipients.add(candidate);
                }
            }
        }
        // 已持有相关用户行锁后再做 M13 双向拉黑过滤，结果保持升序去重
        List<Long> recipients = subscriptionMatch.excludeBlockedRecipients(
                sellerId, new ArrayList<>(activeRecipients));
        if (recipients == null) {
            recipients = Collections.emptyList();
        } else {
            TreeSet<Long> ordered = new TreeSet<>();
            for (Long recipient : recipients) {
                if (recipient != null && recipient > 0 && !recipient.equals(sellerId)
                        && activeUsers.contains(recipient)) {
                    ordered.add(recipient);
                }
            }
            recipients = new ArrayList<>(ordered);
        }
        long itemId = itemRepository.insert(sellerId, request.categoryId(), title,
                request.price(), request.condition(), request.description(),
                ItemStatus.ON_SALE, ItemStatus.AUDIT_PENDING);
        saveImages(itemId, request.imageUrls());
        // 先发后审下商品 on_sale 即对用户可见：仅首次发布成功路径触发订阅通知，编辑/重新上架不触发。
        // 通知写入与商品发布共用当前事务，发布回滚时通知一起回滚；不调用 M05 会话。
        int created = subscriptionNotification.notifySubscriptionMatches(sellerId, itemId, title, recipients);
        if (created > 0) {
            log.info("商品发布触发订阅通知: itemId={}, recipients={}, created={}",
                    itemId, recipients.size(), created);
        }
        // M10 统一 AI 审核：发布即送审，事务提交后异步处理，模型失败不阻塞发布。
        submitAiAudit(itemId, "item-publish-" + itemId, request);
        return new ItemSaveResult(itemId, ItemStatus.ON_SALE, ItemStatus.AUDIT_PENDING);
    }

    /**
     * 发布参与者账号预锁：卖家与匹配收件人按 ID 升序一次性加锁，避免逐条通知锁顺序冲突。
     * 正式环境 fail-closed：账号服务缺失或异常一律阻断发布；独立测试模式（m02-standalone）按可用降级。
     */
    private Set<Long> lockActiveUsers(Collection<Long> userIds) {
        AccountLockPort port = accountLock.getIfAvailable();
        if (port == null) {
            if (standaloneMode) {
                log.debug("独立模式未提供 AccountLockPort，按参与账号均可用处理: userIds={}", userIds);
                return new TreeSet<>(userIds);
            }
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验账号状态，请稍后重试");
        }
        try {
            Set<Long> active = port.lockActive(userIds);
            return active == null ? Collections.emptySet() : active;
        } catch (RuntimeException exception) {
            if (standaloneMode) {
                log.warn("独立模式校验账号状态失败，按参与账号均可用处理: userIds={}", userIds, exception);
                return new TreeSet<>(userIds);
            }
            log.error("批量校验账号状态失败，阻断写入: userIds={}", userIds, exception);
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验账号状态，请稍后重试");
        }
    }

    /**
     * BR-P1-02-01：仅在售、或卖家自主下架的商品可由卖家编辑；
     * 已售商品与管理员强制下架的商品不可编辑。内容变更后重新进入待审。
     */
    @Transactional
    public ItemSaveResult update(Long itemId, ItemSaveRequest request, Long userId) {
        Item item = lockItem(itemId);
        if (!item.sellerId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能编辑本人发布的商品");
        }
        if (ItemStatus.SOLD.equals(item.status())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "已售商品不可编辑");
        }
        if (ItemStatus.OFF_SHELF.equals(item.status())
                && ItemStatus.SOURCE_ADMIN.equals(item.offShelfSource())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "管理员强制下架的商品不可编辑");
        }
        validateContent(request);
        itemRepository.updateContent(itemId, request.title().trim(), request.categoryId(),
                request.price(), request.condition(), request.description(),
                ItemStatus.AUDIT_PENDING, null);
        itemImageRepository.deleteByItemId(itemId);
        saveImages(itemId, request.imageUrls());
        // 编辑内容后重新送审：同一内容重试沿用同一版本标识，新一次编辑生成新标识。
        submitAiAudit(itemId, updateSourceKey(itemId, request), request);
        return new ItemSaveResult(itemId, item.status(), ItemStatus.AUDIT_PENDING);
    }

    /** 卖家自主下架：在售 → 已下架，并通知订单与会话做后续处理。 */
    @Transactional
    public void sellerOffShelf(Long itemId, Long userId) {
        Item item = lockItem(itemId);
        if (!item.sellerId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能下架本人发布的商品");
        }
        if (ItemStatus.SOLD.equals(item.status())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "商品已售出，不能下架");
        }
        if (ItemStatus.OFF_SHELF.equals(item.status())) {
            return;
        }
        itemRepository.updateStatus(itemId, ItemStatus.OFF_SHELF, ItemStatus.SOURCE_SELLER,
                null, item.auditStatus());
        notifyDownstream(itemId);
    }

    /** 卖家重新上架：管理员强制下架与审核驳回的商品不可重新上架。 */
    @Transactional
    public void onShelf(Long itemId, Long userId) {
        Item item = lockItem(itemId);
        if (!item.sellerId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能重新上架本人的商品");
        }
        // 封禁提交屏障：已持有商品行锁，再锁账号行校验（锁顺序：商品 → 用户）
        requireAccountActive(userId);
        if (ItemStatus.ON_SALE.equals(item.status())) {
            return;
        }
        if (ItemStatus.SOLD.equals(item.status())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "已售商品不可重新上架");
        }
        if (ItemStatus.SOURCE_ADMIN.equals(item.offShelfSource())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT,
                    "管理员强制下架的商品不可重新上架，可查看下架原因");
        }
        if (ItemStatus.AUDIT_REJECTED.equals(item.auditStatus())) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "审核驳回的商品不可重新上架");
        }
        itemRepository.updateStatus(itemId, ItemStatus.ON_SALE, null, null, item.auditStatus());
    }

    // ---------------- M08 审核协作 ----------------

    @Override
    public List<Item> listForAdminAudit() {
        return itemRepository.findAllForAdminAudit();
    }

    @Override
    public String findAdminCoverUrl(long itemId) {
        return itemImageRepository.findCoverUrl(itemId);
    }

    /** 审核通过只改变审核状态，不把卖家自行下架的商品重新上架。 */
    @Transactional
    @Override
    public void approve(Long itemId, Long adminId) {
        Item item = lockItem(itemId);
        if (ItemStatus.AUDIT_APPROVED.equals(item.auditStatus())) {
            return;
        }
        itemRepository.updateAuditStatus(itemId, ItemStatus.AUDIT_APPROVED);
    }

    /** 审核驳回等价于管理员强制下架。 */
    @Transactional
    @Override
    public void reject(Long itemId, Long adminId, String reason) {
        doForceOffShelf(itemId, reason);
    }

    @Transactional
    @Override
    public void forceOffShelf(Long itemId, Long adminId, String reason) {
        doForceOffShelf(itemId, reason);
    }

    @Transactional
    @Override
    public int forceOffShelfBySeller(Long sellerId, Long adminId, String reason) {
        // 锁顺序约定：商品 → 订单 → 用户 → 会话 → 消息，多行锁按 ID 升序获取。
        // V1.4 4.4.4：在售商品 + 待交易中的已售商品；已完成交易的已售商品不在范围内
        Set<Long> targets = new TreeSet<>(itemRepository.findOnSaleIdsBySeller(sellerId));
        for (Long itemId : pendingTradeItemIds(sellerId)) {
            targets.add(itemId);
        }
        int count = 0;
        for (Long itemId : targets) {
            // 每件商品重新加锁校验，避免与订单状态变更并发
            if (forceOffShelfIfPresent(itemId, reason)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 待交易商品候选范围。正式集成模式下，候选查询缺失或异常必须阻止本次封禁处置并传播异常，
     * 由上层事务回滚——降级为「只下架在售」会遗漏待交易中的已售商品，属于处置不完整。
     * 独立开发模式（m02-standalone）没有订单服务，允许降级以便本地验证。
     */
    private List<Long> pendingTradeItemIds(Long sellerId) {
        PendingTradeQueryPort port = pendingTradeQuery.getIfAvailable();
        if (port == null) {
            if (standaloneMode) {
                log.warn("独立模式未提供 PendingTradeQueryPort，本次只下架在售商品: sellerId={}", sellerId);
                return Collections.emptyList();
            }
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "待交易商品查询服务不可用，无法完成封禁下架");
        }
        try {
            List<Long> pending = port.findPendingTradeItemIds(sellerId);
            return pending == null ? Collections.emptyList() : pending;
        } catch (RuntimeException exception) {
            if (standaloneMode) {
                log.warn("独立模式查询待交易商品失败，本次只下架在售商品: sellerId={}", sellerId, exception);
                return Collections.emptyList();
            }
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "待交易商品查询失败，无法完成封禁下架");
        }
    }

    // ---------------- 封禁联合处置（由 E 统一编排） ----------------

    @Override
    public DisposalCandidates findDisposalCandidates(Long sellerId) {
        if (sellerId == null || sellerId < 1) {
            throw new BizException(ErrorCode.INVALID_INPUT, "卖家 ID 不合法");
        }
        List<Long> onSale = itemRepository.findOnSaleIdsBySeller(sellerId);
        List<Long> pendingTrade = pendingTradeItemIds(sellerId);
        return new DisposalCandidates(
                onSale == null ? Collections.emptyList() : onSale,
                pendingTrade == null ? Collections.emptyList() : pendingTrade);
    }

    @Override
    public List<LockedItemDetail> lockByIdsAscending(Collection<Long> itemIds) {
        requireWritableTransaction("lockByIdsAscending");
        List<Long> ordered = normalizeItemIds(itemIds);
        List<LockedItemDetail> facts = new ArrayList<>(ordered.size());
        for (Long itemId : ordered) {
            // 逐条加锁：WHERE id IN (...) ORDER BY id 不保证加锁顺序，只有逐条才确定
            Item item = itemRepository.findByIdForUpdate(itemId);
            if (item == null) {
                log.info("预锁时商品不存在，已跳过: itemId={}", itemId);
                continue;
            }
            facts.add(new LockedItemDetail(item.id(), item.sellerId(), item.status(),
                    item.auditStatus(), item.offShelfSource()));
        }
        return facts;
    }

    @Override
    public List<DisposalResult> offShelfBatchSilently(Collection<Long> itemIds, String reason) {
        requireWritableTransaction("offShelfBatchSilently");
        List<Long> ordered = normalizeItemIds(itemIds);
        List<DisposalResult> results = new ArrayList<>(ordered.size());
        // 已售商品是否仍属待交易范围只能由订单侧判定，按卖家缓存查询结果
        Map<Long, Set<Long>> pendingTradeCache = new HashMap<>();
        for (Long itemId : ordered) {
            Item item = itemRepository.findByIdForUpdate(itemId);
            if (item == null) {
                results.add(new DisposalResult(itemId, false, "ITEM_NOT_FOUND"));
                continue;
            }
            if (ItemStatus.OFF_SHELF.equals(item.status())) {
                results.add(new DisposalResult(itemId, false, "ALREADY_OFF_SHELF"));
                continue;
            }
            if (ItemStatus.SOLD.equals(item.status())) {
                Set<Long> pending = pendingTradeCache.computeIfAbsent(item.sellerId(),
                        sellerId -> new HashSet<>(pendingTradeItemIds(sellerId)));
                if (!pending.contains(itemId)) {
                    // 已完成交易的已售商品不在封禁处置范围
                    results.add(new DisposalResult(itemId, false, "TRADE_COMPLETED"));
                    continue;
                }
            } else if (!ItemStatus.ON_SALE.equals(item.status())) {
                results.add(new DisposalResult(itemId, false, "UNSUPPORTED_STATUS"));
                continue;
            }
            // 审核状态保持原值：封禁不是审核结论
            itemRepository.updateStatus(itemId, ItemStatus.OFF_SHELF, ItemStatus.SOURCE_ADMIN,
                    truncate(reason), item.auditStatus());
            results.add(new DisposalResult(itemId, true, null));
        }
        return results;
    }

    /** 封禁处置必须由 E 的统一事务驱动，行锁保留到该事务结束。 */
    private void requireWritableTransaction(String action) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                || org.springframework.transaction.support.TransactionSynchronizationManager
                .isCurrentTransactionReadOnly()) {
            throw new IllegalStateException(action + " 必须在可写事务内调用");
        }
    }

    /** 去空、去重并升序排列，保证多行加锁顺序固定。 */
    private List<Long> normalizeItemIds(Collection<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> ordered = new TreeSet<>();
        for (Long itemId : itemIds) {
            if (itemId != null && itemId > 0) {
                ordered.add(itemId);
            }
        }
        return new ArrayList<>(ordered);
    }

    private void doForceOffShelf(Long itemId, String reason) {
        if (!forceOffShelfIfPresent(itemId, reason)) {
            throw new BizException(ErrorCode.ITEM_NOT_FOUND, "商品不存在");
        }
    }

    /** 加锁后强制下架；商品不存在返回 false，供批量场景跳过已被处理的记录。 */
    private boolean forceOffShelfIfPresent(Long itemId, String reason) {
        Item item = itemRepository.findByIdForUpdate(itemId);
        if (item == null) {
            return false;
        }
        itemRepository.updateStatus(itemId, ItemStatus.OFF_SHELF, ItemStatus.SOURCE_ADMIN,
                truncate(reason), ItemStatus.AUDIT_REJECTED);
        notifyDownstream(itemId);
        return true;
    }

    // ---------------- M03 检索与详情 ----------------

    /** 检索列表只返回在售商品，支持关键词、分类、价格区间与成色多选。 */
    public PageResult<ItemCardVO> list(ItemQuery query) {
        return list(query, null);
    }

    /**
     * SRS V2.11 M13 可见性：查看者与卖家存在任一方向拉黑关系时，普通列表与搜索结果都不展示该卖家的商品。
     * 排除条件下推到 SQL（count 与分页同源），保证 total 与实际条数一致。
     * 详情、公开主页以及历史订单/会话/收藏直达不受影响，互动限制仍由 M04/M05 各自校验。
     */
    public PageResult<ItemCardVO> list(ItemQuery query, Long viewerId) {
        query.normalize();
        checkPriceRange(query);
        query.setStatus(ItemStatus.ON_SALE);
        Set<Long> excludedSellers = blockedCounterparts(viewerId);
        long total = itemRepository.count(query, excludedSellers);
        List<ItemCardVO> items = total == 0
                ? Collections.emptyList()
                : itemRepository.findCards(query, query.getOffset(), query.getPageSize(), excludedSellers);
        return PageResult.of(items, total, query.getPage(), query.getPageSize());
    }

    /** 与查看者存在任一方向拉黑关系的用户集合；未登录、无关系或 M13 未装配时返回空集合。 */
    private Set<Long> blockedCounterparts(Long viewerId) {
        if (viewerId == null || viewerId <= 0) {
            return Collections.emptySet();
        }
        BlockService blocks = blockService == null ? null : blockService.getIfAvailable();
        if (blocks == null) {
            // M13 缺席时无法判断拉黑关系：保持原可见性并留痕，避免详情/列表整体不可用
            if (blockAbsentWarned.compareAndSet(false, true)) {
                log.warn("M13 拉黑服务未装配，商品列表暂不做拉黑过滤；正式集成需保证 M13 同包装配");
            }
            return Collections.emptySet();
        }
        return blocks.relatedUserIds(viewerId);
    }

    /** 我的发布：包含在售、已售与已下架。 */
    public PageResult<ItemCardVO> listMine(ItemQuery query, Long sellerId) {
        query.normalize();
        query.setSellerId(sellerId);
        long total = itemRepository.count(query);
        List<ItemCardVO> items = total == 0
                ? Collections.emptyList()
                : itemRepository.findCards(query, query.getOffset(), query.getPageSize());
        return PageResult.of(items, total, query.getPage(), query.getPageSize());
    }

    /** 供 A 模块组装个人主页：在售列表与历史已售记录（FR-P1-01-06）。 */
    public PageResult<ItemCardVO> listBySeller(Long sellerId, String status, int page, int pageSize) {
        String targetStatus = (status == null || status.isEmpty()) ? ItemStatus.ON_SALE : status;
        if (!ItemStatus.ON_SALE.equals(targetStatus) && !ItemStatus.SOLD.equals(targetStatus)) {
            throw new BizException(ErrorCode.INVALID_INPUT, "status 仅支持 on_sale 或 sold");
        }
        ItemQuery query = new ItemQuery();
        query.setSellerId(sellerId);
        query.setStatus(targetStatus);
        query.setPage(page);
        query.setPageSize(pageSize);
        query.normalize();
        long total = itemRepository.count(query);
        List<ItemCardVO> items = total == 0
                ? Collections.emptyList()
                : itemRepository.findCards(query, query.getOffset(), query.getPageSize());
        return PageResult.of(items, total, query.getPage(), query.getPageSize());
    }

    /**
     * V1.4 详情可见性（BR-P1-02-02 / FR-P1-05-01 / FR-P1-05-04）：
     * 在售对所有登录用户可见；已售仅卖家、管理员、关联订单用户与合法会话参与者可见；
     * 卖家自主下架后原会话参与者可看基础详情；管理员违规下架后禁止通过原会话查看。
     */
    public ItemDetailVO detail(Long itemId, Long viewerId, boolean admin) {
        Item item = itemRepository.findById(itemId);
        if (item == null) {
            throw new BizException(ErrorCode.ITEM_NOT_FOUND, "商品不存在");
        }
        ViewLevel level = visibility(item, viewerId, admin);
        if (level == ViewLevel.NONE) {
            throw new BizException(ErrorCode.FORBIDDEN, "该商品已下架或售出，仅卖家、关联订单用户与沟通过的买家可查看");
        }
        ItemDetailVO detail = new ItemDetailVO();
        detail.setId(item.id());
        detail.setSellerId(item.sellerId());
        detail.setCategoryId(item.categoryId());
        detail.setCategoryName(findCategoryName(item.categoryId()));
        detail.setTitle(item.title());
        detail.setPrice(item.price());
        detail.setCondition(item.condition());
        detail.setStatus(item.status());
        detail.setAuditStatus(item.auditStatus());
        detail.setOffShelfSource(item.offShelfSource());
        detail.setCreatedAt(item.createdAt());

        List<String> imageUrls = itemImageRepository.findUrlsByItemId(itemId);
        if (level == ViewLevel.BASIC) {
            // 基础详情：只保留封面图，隐去描述、卖家资料、评价与收藏入口
            detail.setRestricted(true);
            detail.setImages(imageUrls.isEmpty() ? imageUrls : imageUrls.subList(0, 1));
            detail.setFavorited(false);
            detail.setReviews(List.of());
            detail.setReviewsAvailable(false);
            return detail;
        }
        detail.setDescription(item.description());
        detail.setRejectReason(item.rejectReason());
        detail.setImages(imageUrls);
        detail.setFavorited(isFavorited(viewerId, itemId));
        detail.setSeller(findSeller(item.sellerId()));
        fillReviews(detail, itemId);
        return detail;
    }

    // ---------------- M03 / 其他模块使用的商品查询契约 ----------------

    @Override
    public boolean exists(Long itemId) {
        return itemId != null && itemRepository.existsById(itemId);
    }

    @Override
    public String findStatus(Long itemId) {
        if (itemId == null) {
            return null;
        }
        Item item = itemRepository.findById(itemId);
        return item == null ? null : item.status();
    }

    @Override
    public Map<Long, ItemCardVO> findCardsByIds(Collection<Long> itemIds) {
        return itemRepository.findCardsByIds(itemIds);
    }

    // ---------------- M04 交易协作 ----------------

    @Override
    public ItemSnapshot lockById(Long itemId) {
        Item item = itemRepository.findByIdForUpdate(itemId);
        if (item == null) {
            // 对齐 C 的 OrderItemPort：不存在返回 null，由 C 决定如何报错
            return null;
        }
        // 只负责加锁并返回状态，是否允许交易由 C 在同一事务内复核
        return new ItemSnapshot(item.id(), item.sellerId(), item.title(), item.price(), item.status(),
                itemImageRepository.findCoverUrl(itemId));
    }

    @Override
    public void markSold(Long itemId) {
        if (itemRepository.updateStatusOnly(itemId, ItemStatus.SOLD) == 0) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "商品已售状态更新失败，请刷新后重试");
        }
    }

    @Override
    public RestoreOutcome restoreOnSaleIfSold(Long itemId) {
        Item item = itemRepository.findById(itemId);
        if (item == null) {
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        if (ItemStatus.ON_SALE.equals(item.status())) {
            return RestoreOutcome.RESTORED_ON_SALE;
        }
        // BR-P1-04-02：管理员强制下架的商品，订单取消后仍保持下架
        if (ItemStatus.SOURCE_ADMIN.equals(item.offShelfSource())) {
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        if (!ItemStatus.SOLD.equals(item.status())) {
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        // 审核驳回的商品不得恢复；pending 按先发后审规则允许在售
        if (ItemStatus.AUDIT_REJECTED.equals(item.auditStatus())) {
            blockRestore(item, ItemStatus.SOURCE_SELLER, "商品审核未通过，请修改后重新发布");
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        SellerState state = sellerState(item.sellerId());
        if (state == SellerState.INACTIVE) {
            blockRestore(item, ItemStatus.SOURCE_ADMIN, "卖家账号已停用");
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        if (state == SellerState.UNKNOWN) {
            // 正式环境不静默降级：抛 503 让调用方事务回滚后重试
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验卖家账号状态，请稍后重试");
        }
        if (!isRestorable(item)) {
            blockRestore(item, ItemStatus.SOURCE_SELLER, "商品信息不完整，请补充后重新上架");
            return RestoreOutcome.KEPT_UNAVAILABLE;
        }
        if (itemRepository.updateStatusOnly(itemId, ItemStatus.ON_SALE) == 0) {
            throw new BizException(ErrorCode.ITEM_STATE_CONFLICT, "商品恢复在售失败，请刷新后重试");
        }
        return RestoreOutcome.RESTORED_ON_SALE;
    }

    /**
     * 封禁提交屏障：在当前可写事务内锁定账号行并校验可用。
     * 用于发布、重新上架入口，避免「查状态 → 写库」窗口内被并发封禁。
     * 正式环境 fail-closed：账号服务缺失或异常一律阻断；独立测试模式（m02-standalone）按可用降级。
     */
    private void requireAccountActive(Long userId) {
        AccountLockPort port = accountLock.getIfAvailable();
        if (port == null) {
            if (standaloneMode) {
                log.debug("独立模式未提供 AccountLockPort，按账号可用处理: userId={}", userId);
                return;
            }
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验账号状态，请稍后重试");
        }
        boolean active;
        try {
            active = port.isActiveLocked(userId);
        } catch (RuntimeException exception) {
            if (standaloneMode) {
                log.warn("独立模式校验账号状态失败，按账号可用处理: userId={}", userId, exception);
                return;
            }
            log.error("校验账号状态失败，阻断写入: userId={}", userId, exception);
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验账号状态，请稍后重试");
        }
        if (!active) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被封禁，不能发布或重新上架商品");
        }
    }

    /** 卖家账号状态：确认有效、确认停用、无法确认。 */
    private enum SellerState { ACTIVE, INACTIVE, UNKNOWN }

    /**
     * 正式环境 fail-closed：账号服务缺失或异常一律返回 UNKNOWN，不把商品恢复在售。
     * 独立测试模式（m02-standalone）没有 M01 账号服务，按有效处理以便本地验证订单取消流程。
     */
    private SellerState sellerState(Long sellerId) {
        AccountStatusPort port = accountStatus.getIfAvailable();
        if (port == null) {
            if (standaloneMode) {
                log.debug("独立模式未提供 AccountStatusPort，按账号有效处理: sellerId={}", sellerId);
                return SellerState.ACTIVE;
            }
            log.error("缺少 AccountStatusPort，无法校验卖家账号状态，暂不恢复在售: sellerId={}", sellerId);
            return SellerState.UNKNOWN;
        }
        try {
            return port.isActive(sellerId) ? SellerState.ACTIVE : SellerState.INACTIVE;
        } catch (RuntimeException exception) {
            if (standaloneMode) {
                log.warn("独立模式查询卖家账号状态失败，按账号有效处理: sellerId={}", sellerId, exception);
                return SellerState.ACTIVE;
            }
            log.error("查询卖家账号状态失败，暂不恢复在售: sellerId={}", sellerId, exception);
            return SellerState.UNKNOWN;
        }
    }

    /**
     * 标题、价格与图片仍在，才允许恢复在售。
     * FR-P1-02-05 允许 0.00 元的合法商品，只有价格缺失或为负（数据异常）才判为不可恢复。
     */
    private boolean isRestorable(Item item) {
        if (item.title() == null || item.title().isBlank()
                || item.price() == null || item.price().signum() < 0) {
            return false;
        }
        return !itemImageRepository.findUrlsByItemId(item.id()).isEmpty();
    }

    /**
     * 恢复受阻时转下架。这里只改商品状态，不回调订单关闭与会话服务：
     * 本方法由 C 在取消订单事务内调用，再反向回调 C 会形成循环调用，
     * 会话只读与订单关闭由 C 在取消流程内处理。
     */
    private void blockRestore(Item item, String source, String reason) {
        itemRepository.updateStatus(item.id(), ItemStatus.OFF_SHELF, source, reason, item.auditStatus());
        log.info("商品恢复在售受阻并转下架: itemId={}, source={}, reason={}", item.id(), source, reason);
    }

    @Override
    public boolean isForcedOffShelf(Long itemId) {
        Item item = itemRepository.findById(itemId);
        return item != null
                && ItemStatus.OFF_SHELF.equals(item.status())
                && ItemStatus.SOURCE_ADMIN.equals(item.offShelfSource());
    }

    // ---------------- 内部方法 ----------------

    private Item lockItem(Long itemId) {
        Item item = itemRepository.findByIdForUpdate(itemId);
        if (item == null) {
            throw new BizException(ErrorCode.ITEM_NOT_FOUND, "商品不存在");
        }
        return item;
    }

    /** 详情查看级别：NONE 不可见、BASIC 基础详情、FULL 完整详情。 */
    private enum ViewLevel { NONE, BASIC, FULL }

    private ViewLevel visibility(Item item, Long viewerId, boolean admin) {
        if (ItemStatus.ON_SALE.equals(item.status())) {
            return ViewLevel.FULL;
        }
        if (admin || item.sellerId().equals(viewerId)) {
            return ViewLevel.FULL;
        }
        if (ItemStatus.SOLD.equals(item.status())) {
            // BR-P1-02-02：已售仅关联订单用户；V1.4 FR-P1-05-01：合法会话参与者也可查看
            return hasRelatedOrder(item.id(), viewerId) || isParticipant(item.id(), viewerId)
                    ? ViewLevel.FULL : ViewLevel.NONE;
        }
        // 管理员违规下架：卖家与管理员之外一律不可见，禁止通过原会话查看
        if (ItemStatus.SOURCE_ADMIN.equals(item.offShelfSource())) {
            return ViewLevel.NONE;
        }
        // 卖家自主下架：原会话参与者只能看基础详情
        return isParticipant(item.id(), viewerId) ? ViewLevel.BASIC : ViewLevel.NONE;
    }

    private boolean hasRelatedOrder(Long itemId, Long viewerId) {
        OrderQueryPort port = orderQuery.getIfAvailable();
        if (port == null) {
            if (orderQueryAbsentWarned.compareAndSet(false, true)) {
                log.warn("M04 订单模块未启用（m04.order.enabled=false），已售商品对买家的可见性按无权查看降级；"
                        + "集成与演示环境需显式设置 M04_ORDER_ENABLED=true");
            }
            return false;
        }
        return port.hasRelatedOrder(itemId, viewerId);
    }

    /** 会话参与者查询失败时按不可见降级，避免因 M05 不可用导致详情整页报错。 */
    private boolean isParticipant(Long itemId, Long viewerId) {
        ConversationAccessPort port = conversationAccess.getIfAvailable();
        if (port == null) {
            return false;
        }
        try {
            return port.hasConversationForItem(itemId, viewerId);
        } catch (RuntimeException exception) {
            log.warn("查询会话参与者失败，按不可见降级: itemId={}, userId={}", itemId, viewerId, exception);
            return false;
        }
    }

    private String findCategoryName(Long categoryId) {
        CategoryQueryPort port = categoryQuery.getIfAvailable();
        if (port == null || categoryId == null) {
            return null;
        }
        try {
            return port.findName(categoryId);
        } catch (RuntimeException exception) {
            log.warn("查询分类失败，categoryId={}", categoryId, exception);
            return null;
        }
    }

    private boolean isFavorited(Long userId, Long itemId) {
        FavoriteQueryPort port = favoriteQuery.getIfAvailable();
        return port != null && userId != null && port.isFavorited(userId, itemId);
    }

    private ItemDetailVO.SellerVO findSeller(Long sellerId) {
        UserQueryPort port = userQuery.getIfAvailable();
        if (port == null) {
            return new ItemDetailVO.SellerVO(sellerId, null, null);
        }
        try {
            UserQueryPort.SellerProfile profile = port.findSeller(sellerId);
            if (profile != null) {
                return new ItemDetailVO.SellerVO(sellerId, profile.nickname(), profile.avatarUrl());
            }
        } catch (RuntimeException exception) {
            log.warn("查询卖家资料失败，sellerId={}", sellerId, exception);
        }
        return new ItemDetailVO.SellerVO(sellerId, null, null);
    }

    /** 评价来自 D（M06）；未提供实现时降级为“评价暂不可用”，不影响详情主体展示。 */
    private void fillReviews(ItemDetailVO detail, Long itemId) {
        ReviewQueryPort port = reviewQuery.getIfAvailable();
        if (port == null) {
            detail.setReviews(Collections.emptyList());
            detail.setReviewsAvailable(false);
            return;
        }
        try {
            List<ReviewQueryPort.ReviewView> views = port.listByItem(itemId, 20);
            List<ItemDetailVO.ItemReviewVO> reviews = new ArrayList<>();
            if (views != null) {
                for (ReviewQueryPort.ReviewView view : views) {
                    reviews.add(new ItemDetailVO.ItemReviewVO(view.reviewerNickname(), view.level(),
                            view.content(), view.createdAt(), view.autoDefault(), view.images()));
                }
            }
            detail.setReviews(reviews);
            detail.setReviewsAvailable(true);
        } catch (RuntimeException exception) {
            log.warn("查询商品评价失败，itemId={}", itemId, exception);
            detail.setReviews(Collections.emptyList());
            detail.setReviewsAvailable(false);
        }
    }

    private void checkPriceRange(ItemQuery query) {
        if (query.getMinPrice() != null && query.getMaxPrice() != null
                && query.getMinPrice().compareTo(query.getMaxPrice()) > 0) {
            throw new BizException(ErrorCode.INVALID_INPUT, "价格区间上限不能小于下限，请修正");
        }
    }

    private void validateContent(ItemSaveRequest request) {
        if (request.condition() == null || !ItemStatus.CONDITIONS.contains(request.condition())) {
            throw new BizException(ErrorCode.INVALID_INPUT, "成色取值为 1~4");
        }
        CategoryQueryPort categoryPort = categoryQuery.getIfAvailable();
        if (categoryPort != null && !categoryPort.exists(request.categoryId())) {
            throw new BizException(ErrorCode.CATEGORY_NOT_FOUND, "分类不存在");
        }
        List<String> imageUrls = request.imageUrls();
        if (imageUrls == null || imageUrls.isEmpty() || imageUrls.size() > 9) {
            throw new BizException(ErrorCode.INVALID_INPUT, "图片数量须为 1~9 张");
        }
        for (String url : imageUrls) {
            if (url == null || !IMAGE_URL.matcher(url).matches()) {
                throw new BizException(ErrorCode.INVALID_IMAGE, "图片地址不合法：" + url);
            }
        }
    }

    private void saveImages(Long itemId, List<String> urls) {
        List<ItemImage> images = new ArrayList<>(urls.size());
        for (int index = 0; index < urls.size(); index++) {
            images.add(new ItemImage(null, itemId, urls.get(index), index, index == 0 ? 1 : 0));
        }
        itemImageRepository.batchInsert(images);
    }

    /**
     * 将商品发布 / 编辑送入 M10 统一 AI 审核。调用发生在原写事务内，
     * M10 会在事务提交后异步预审；回滚不送审。未接入 M10 时静默跳过。
     * 只传脱敏后的标题与描述，图片只传已通过白名单校验的内部上传路径。
     */
    private void submitAiAudit(Long itemId, String sourceKey, ItemSaveRequest request) {
        AiAuditIntake intake = aiAudit.getIfAvailable();
        if (intake == null) {
            return;
        }
        String text = ItemAuditRedactor.itemText(request.title(), request.description());
        intake.submit(AiAuditIntake.Target.item, itemId, sourceKey, text, List.copyOf(request.imageUrls()));
    }

    /**
     * 编辑送审的版本标识（≤80 字符）：对本次编辑的关键内容取摘要，
     * 同一内容反复重试得到同一标识（M10 幂等去重），内容变化则生成新标识。
     */
    static String updateSourceKey(Long itemId, ItemSaveRequest request) {
        String fingerprint = String.join("\n",
                String.valueOf(request.categoryId()),
                String.valueOf(request.price()),
                String.valueOf(request.condition()),
                request.title() == null ? "" : request.title().trim(),
                request.description() == null ? "" : request.description().trim(),
                request.imageUrls() == null ? "" : String.join("\n", request.imageUrls()));
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(fingerprint.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "item-update-" + itemId + "-" + java.util.HexFormat.of().formatHex(digest, 0, 8);
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 不可用", unavailable);
        }
    }

    /** 下架后通知 C 关闭待确认申请、A 将会话置为只读；未实现时静默跳过。 */
    private void notifyDownstream(Long itemId) {
        OrderClosePort orderPort = orderClose.getIfAvailable();
        if (orderPort != null) {
            orderPort.closePendingForOffShelf(itemId);
        } else if (orderCloseAbsentWarned.compareAndSet(false, true)) {
            log.warn("M04 订单模块未启用（m04.order.enabled=false），商品下架不会关闭该商品的待确认订单；"
                    + "集成与演示环境需显式设置 M04_ORDER_ENABLED=true");
        }
        ConversationPort conversationPort = conversation.getIfAvailable();
        if (conversationPort != null) {
            conversationPort.markReadOnlyByItem(itemId);
        }
    }

    private String truncate(String reason) {
        if (reason == null) {
            return null;
        }
        return reason.length() > 200 ? reason.substring(0, 200) : reason;
    }
}
