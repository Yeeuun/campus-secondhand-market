package com.campusmarket.m08admin.service;

import com.campusmarket.m01auth.service.AccountStatusService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.ItemGovernancePort;
import com.campusmarket.m02item.service.ItemTradePort;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.service.AccountBanOrderService;
import com.campusmarket.m04order.service.AccountBanOrderService.BanOrderCandidate;
import com.campusmarket.m05message.service.OrderNoticeCommand;
import com.campusmarket.m05message.service.OrderNoticeEventType;
import com.campusmarket.m05message.service.OrderNoticeService;
import com.campusmarket.m08admin.dto.UserBanResponse;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class UserBanService {
    private final AdminActorResolver actors;
    private final ObjectProvider<AccountBanOrderService> orders;
    private final ItemGovernancePort items;
    private final ItemTradePort tradeItems;
    private final UserDirectoryService users;
    private final AccountStatusService accountStatuses;
    private final OrderNoticeService notices;
    private final AuditLogRepository audit;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    public UserBanService(AdminActorResolver actors, ObjectProvider<AccountBanOrderService> orders,
                          ItemGovernancePort items, ItemTradePort tradeItems, UserDirectoryService users,
                          AccountStatusService accountStatuses, OrderNoticeService notices,
                          AuditLogRepository audit, ObjectMapper json, PlatformTransactionManager manager) {
        this.actors = actors;
        this.orders = orders;
        this.items = items;
        this.tradeItems = tradeItems;
        this.users = users;
        this.accountStatuses = accountStatuses;
        this.notices = notices;
        this.audit = audit;
        this.json = json;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public UserBanResponse ban(long userId, String reason) {
        return banWithCompletion(userId, reason, () -> {});
    }

    public UserBanResponse banWithCompletion(long userId, String reason, Runnable completion) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("封禁重试必须由非事务入口发起");
        }
        long actorId = actors.requireAdminId();
        if (userId < 1 || reason == null || reason.trim().isEmpty() || reason.trim().length() > 200) {
            throw new IllegalArgumentException("用户 ID 或封禁理由不合法");
        }
        if (userId == actorId) throw forbidden();
        var orderService = orders.getIfAvailable();
        if (orderService == null) {
            throw new AdminApiException(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "订单服务尚未启用");
        }
        String normalizedReason = reason.trim();
        for (int attempt = 0; attempt < 3; attempt++) {
            var orderCandidates = orderService.collectBanOrderCandidates(userId);
            var itemCandidates = items.findDisposalCandidates(userId);
            try {
                return transaction.execute(status -> banOnce(actorId, userId, normalizedReason,
                        orderService, orderCandidates, itemCandidates, completion));
            } catch (AccountBanOrderService.BanScopeConflictException conflict) {
                if (attempt == 2) {
                    throw new AdminApiException(HttpStatus.CONFLICT, "BAN_SCOPE_CONFLICT",
                            "本次封禁未生效，请稍后重试");
                }
            }
        }
        throw new IllegalStateException("封禁重试次数异常");
    }

    public UserBanResponse unban(long userId, String reason) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("解封需要独立的事务入口");
        }
        long actorId = actors.requireAdminId();
        if (userId < 1 || reason == null || reason.trim().isEmpty() || reason.trim().length() > 200) {
            throw new IllegalArgumentException("用户 ID 或解封理由不合法");
        }
        return transaction.execute(status -> {
            var target = users.lockAll(List.of(userId)).get(0);
            if (!"user".equals(target.role())) {
                throw new AdminApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "不能解封管理员账号");
            }
            if (!"banned".equals(target.status())) {
                return new UserBanResponse(userId, target.status(), 0, 0, "该用户未处于封禁状态");
            }
            accountStatuses.setBanned(userId, false);
            audit.append(actorId, "user", userId, "USER_UNBANNED", reason.trim());
            return new UserBanResponse(userId, "active", 0, 0, "解封成功");
        });
    }

    private UserBanResponse banOnce(long actorId, long userId, String reason,
                                    AccountBanOrderService orderService, List<BanOrderCandidate> orderCandidates,
                                    ItemGovernancePort.DisposalCandidates itemCandidates, Runnable completion) {
        TreeSet<Long> itemIds = new TreeSet<>(itemCandidates.onSaleItemIds());
        itemIds.addAll(itemCandidates.pendingTradeItemIds());
        orderCandidates.forEach(candidate -> itemIds.add(candidate.itemId()));
        var lockedItems = items.lockByIdsAscending(itemIds);
        var lockedItemIds = new TreeSet<Long>();
        lockedItems.forEach(item -> lockedItemIds.add(item.itemId()));
        if (!lockedItemIds.equals(itemIds)) throw scopeChanged();

        var token = orderService.lockBanOrders(userId, orderCandidates, itemIds);
        TreeSet<Long> userIds = new TreeSet<>();
        userIds.add(userId);
        orderCandidates.forEach(candidate -> {
            userIds.add(candidate.buyerId());
            userIds.add(candidate.sellerId());
        });
        var lockedUsers = users.lockAll(userIds);
        if (actors.requireAdminId() != actorId) throw forbidden();
        var target = lockedUsers.stream().filter(user -> user.id() == userId).findFirst()
                .orElseThrow(UserBanService::scopeChanged);
        if ("admin".equals(target.role())) throw forbidden();
        if (!"user".equals(target.role())) throw new IllegalStateException("未知账号角色");

        orderService.verifyBanScope(userId, token, userIds);
        var currentItems = items.findDisposalCandidates(userId);
        if (!sameIds(itemCandidates.onSaleItemIds(), currentItems.onSaleItemIds())
                || !sameIds(itemCandidates.pendingTradeItemIds(), currentItems.pendingTradeItemIds())) {
            throw scopeChanged();
        }

        boolean firstBan = !"banned".equals(target.status());
        if (firstBan) accountStatuses.setBanned(userId, true);
        TreeSet<Long> sellerItems = new TreeSet<>(currentItems.onSaleItemIds());
        sellerItems.addAll(currentItems.pendingTradeItemIds());
        var dispositions = items.offShelfBatchSilently(sellerItems, reason);
        var cancelled = orderService.cancelForAccountBan(userId, token, reason).cancelledOrders();
        var restored = new ArrayList<Long>();
        var kept = new ArrayList<Long>();
        for (var order : cancelled) {
            if (order.buyerId() == userId && order.previousStatus() == OrderStatus.PENDING_TRADE) {
                if (tradeItems.restoreOnSaleIfSold(order.itemId()) == ItemTradePort.RestoreOutcome.RESTORED_ON_SALE) {
                    restored.add(order.itemId());
                } else {
                    kept.add(order.itemId());
                }
            }
        }
        if (!cancelled.isEmpty()) {
            var commands = new ArrayList<OrderNoticeCommand>();
            for (var order : cancelled) {
                commands.add(new OrderNoticeCommand(order.orderId(), order.itemId(), order.buyerId(), order.sellerId(),
                        order.buyerId(), OrderNoticeEventType.ACCOUNT_BANNED_CANCELLED));
                commands.add(new OrderNoticeCommand(order.orderId(), order.itemId(), order.buyerId(), order.sellerId(),
                        order.sellerId(), OrderNoticeEventType.ACCOUNT_BANNED_CANCELLED));
            }
            notices.sendOrderNotices(commands);
        }
        var offShelf = dispositions.stream().filter(ItemGovernancePort.DisposalResult::disposed)
                .map(ItemGovernancePort.DisposalResult::itemId).toList();
        if (firstBan || !cancelled.isEmpty() || !offShelf.isEmpty()) {
            var detail = new BanAuditDetail(cancelled.stream().map(AccountBanOrderService.CancelledOrder::orderId).toList(),
                    offShelf, dispositions, restored, kept);
            audit.appendBan(actorId, userId, firstBan ? "USER_BANNED" : "USER_BAN_SUPPLEMENTED",
                    reason, toJson(detail));
        }
        completion.run();
        String message = firstBan ? "封禁成功" : cancelled.isEmpty() && offShelf.isEmpty()
                ? "该用户已处于封禁状态" : "封禁补充处置完成";
        return new UserBanResponse(userId, "banned", cancelled.size(), offShelf.size(), message);
    }

    private String toJson(BanAuditDetail detail) {
        try { return json.writeValueAsString(detail); }
        catch (JsonProcessingException exception) { throw new IllegalStateException("封禁审计详情无法序列化", exception); }
    }

    private static boolean sameIds(List<Long> left, List<Long> right) {
        return Set.copyOf(left).equals(Set.copyOf(right));
    }

    private static AccountBanOrderService.BanScopeConflictException scopeChanged() {
        return new AccountBanOrderService.BanScopeConflictException("封禁候选范围已变化");
    }

    private static AdminApiException forbidden() {
        return new AdminApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "不能封禁管理员账号");
    }

    private record BanAuditDetail(List<Long> cancelledOrderIds, List<Long> offShelfItemIds,
                                  List<ItemGovernancePort.DisposalResult> itemResults,
                                  List<Long> restoredItemIds, List<Long> keptUnavailableItemIds) {}
}
