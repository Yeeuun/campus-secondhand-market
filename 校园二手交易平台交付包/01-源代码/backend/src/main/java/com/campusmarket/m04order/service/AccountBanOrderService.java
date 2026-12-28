package com.campusmarket.m04order.service;

import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Internal C capabilities for E orchestration. No item or notification calls. */
@Service
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class AccountBanOrderService {
    private final TradeOrderRepository orders;
    private final Object resourceKey = new Object();

    public AccountBanOrderService(TradeOrderRepository orders) { this.orders = orders; }

    public record BanOrderCandidate(long orderId, long itemId, long buyerId, long sellerId, OrderStatus status) {}
    public record CancelledOrder(long orderId, long itemId, long buyerId, long sellerId,
                                 OrderStatus previousStatus, LocalDateTime cancelledAt) {}
    public record BanCancellationResult(List<CancelledOrder> cancelledOrders, List<Long> sellerPendingTradeItemIds) {
        public BanCancellationResult { cancelledOrders = List.copyOf(cancelledOrders); sellerPendingTradeItemIds = List.copyOf(sellerPendingTradeItemIds); }
    }
    /** Opaque identity, created only by C and valid only in its originating transaction. */
    public static final class LockedScope { private LockedScope() {} }
    public static class BanScopeConflictException extends RuntimeException {
        public BanScopeConflictException(String message) { super(message); }
    }
    private static final class State {
        final LockedScope token = new LockedScope();
        final long userId;
        final Set<Long> items;
        final Map<Long, BanOrderCandidate> locked;
        boolean verified;
        boolean consumed;
        State(long userId, Set<Long> items, Map<Long, BanOrderCandidate> locked) {
            this.userId = userId; this.items = Set.copyOf(items); this.locked = Map.copyOf(locked);
        }
    }

    public List<BanOrderCandidate> collectBanOrderCandidates(long userId) {
        positive(userId);
        return orders.findActiveForUser(userId).stream().map(AccountBanOrderService::candidate).toList();
    }

    /**
     * E provides the existing writable transaction. B must have locked all relevant items first.
     * itemIds is scope information, not proof of a B lock. C locks orders itself in ID order;
     * no item lock or notification is acquired here. C cannot independently verify B's locks.
     */
    public LockedScope lockBanOrders(long userId, Collection<BanOrderCandidate> candidates, Collection<Long> itemIds) {
        writable(); positive(userId);
        if (TransactionSynchronizationManager.hasResource(resourceKey)) throw new IllegalStateException("Ban scope already exists in transaction");
        if (candidates == null || itemIds == null) throw new IllegalArgumentException("Candidates and item scope required");
        var items = new TreeSet<Long>();
        for (Long id : itemIds) { if (id == null || id < 1) throw new IllegalArgumentException("Invalid item ID"); items.add(id); }
        var sorted = new TreeMap<Long, BanOrderCandidate>();
        for (var c : candidates) {
            if (c == null || c.orderId() < 1 || c.itemId() < 1 || c.buyerId() < 1 || c.sellerId() < 1
                    || c.buyerId() == c.sellerId() || (c.buyerId() != userId && c.sellerId() != userId)
                    || !items.contains(c.itemId()) || !active(c.status())) throw new IllegalArgumentException("Invalid candidate or item scope");
            var old = sorted.putIfAbsent(c.orderId(), c);
            if (old != null && !old.equals(c)) throw new BanScopeConflictException("Conflicting duplicate candidate");
        }
        var locked = new TreeMap<Long, BanOrderCandidate>();
        for (var c : sorted.values()) {
            var actual = orders.findByIdForUpdate(c.orderId()).map(AccountBanOrderService::candidate)
                    .orElseThrow(() -> new BanScopeConflictException("Candidate order disappeared"));
            if (actual.itemId() != c.itemId() || actual.buyerId() != c.buyerId() || actual.sellerId() != c.sellerId())
                throw new BanScopeConflictException("Order facts changed");
            locked.put(actual.orderId(), actual);
        }
        var state = new State(userId, items, locked);
        TransactionSynchronizationManager.bindResource(resourceKey, state);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void suspend() { TransactionSynchronizationManager.unbindResource(resourceKey); }
            @Override public void resume() { TransactionSynchronizationManager.bindResource(resourceKey, state); }
            @Override public void savepointRollback(Object savepoint) { state.consumed = true; }
            @Override public void afterCompletion(int status) {
                state.consumed = true;
                if (TransactionSynchronizationManager.getResource(resourceKey) == state) TransactionSynchronizationManager.unbindResource(resourceKey);
            }
        });
        return state.token;
    }

    /**
     * After B item locks, C order locks and A user locks, E calls in the same READ_COMMITTED
     * transaction. User IDs are scope only; A owns user locks and the account commit barrier.
     * New candidates cause conflict; this method never acquires additional row locks.
     */
    public List<BanOrderCandidate> verifyBanScope(long userId, LockedScope token, Collection<Long> userIds) {
        var state = state(userId, token);
        state.verified = false;
        state.consumed = true; // Any failed verification permanently invalidates this scope.
        if (userIds == null || userIds.stream().anyMatch(id -> id == null || id < 1)) throw new IllegalArgumentException("Invalid user scope");
        var users = Set.copyOf(userIds);
        if (!users.contains(userId)) throw new BanScopeConflictException("Target user outside scope");
        var active = collectBanOrderCandidates(userId);
        for (var order : active) {
            var locked = state.locked.get(order.orderId());
            if (locked == null || !locked.equals(order) || !state.items.contains(order.itemId())
                    || !users.contains(order.buyerId()) || !users.contains(order.sellerId()))
                throw new BanScopeConflictException("Active order scope changed");
        }
        state.verified = true;
        state.consumed = false;
        return List.copyOf(active);
    }

    /**
     * Same writable transaction and successfully verified scope required. pending_confirm does
     * not occupy an item: a banned buyer's pending request must not take the seller's item down.
     * B owns buyer pending_trade restoration; C never restores a banned seller's item. Seller
     * pending_trade item IDs are captured before cancellation. E later sends notifications only
     * for returned successes; this method does not touch items, notices or audit. Seller pending
     * requests use this single batch operation, not a separate close-by-seller entry point.
     */
    public BanCancellationResult cancelForAccountBan(long userId, LockedScope token, String reason) {
        var state = state(userId, token);
        if (!state.verified) throw new IllegalStateException("Scope must be verified");
        if (reason == null || reason.isBlank() || reason.trim().length() > 200) throw new IllegalArgumentException("Reason must contain 1..200 characters");
        state.consumed = true;
        var time = OrderBusinessClock.now();
        var cancelled = new ArrayList<CancelledOrder>();
        var sellerItems = new TreeSet<Long>();
        for (var order : new TreeMap<>(state.locked).values()) {
            if (!active(order.status())) continue;
            if (order.sellerId() == userId && order.status() == OrderStatus.PENDING_TRADE) sellerItems.add(order.itemId());
            if (!orders.cancel(order.orderId(), order.status(), CancelBy.SYSTEM, reason.trim(), time))
                throw new BanScopeConflictException("Order changed during cancellation");
            cancelled.add(new CancelledOrder(order.orderId(), order.itemId(), order.buyerId(), order.sellerId(), order.status(), time));
        }
        return new BanCancellationResult(cancelled, List.copyOf(sellerItems));
    }

    private State state(long userId, LockedScope token) {
        writable(); positive(userId);
        var value = TransactionSynchronizationManager.getResource(resourceKey);
        if (!(value instanceof State state) || state.token != token || state.userId != userId || state.consumed)
            throw new IllegalStateException("Invalid or expired ban scope");
        return state;
    }
    private static void writable() {
        if (!TransactionSynchronizationManager.isActualTransactionActive() || !TransactionSynchronizationManager.isSynchronizationActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) throw new IllegalStateException("Existing writable transaction required");
    }
    private static void positive(long id) { if (id < 1) throw new IllegalArgumentException("userId must be positive"); }
    private static boolean active(OrderStatus status) { return status == OrderStatus.PENDING_CONFIRM || status == OrderStatus.PENDING_TRADE; }
    private static BanOrderCandidate candidate(TradeOrder o) {
        return new BanOrderCandidate(o.getId(), o.getItemId(), o.getBuyerId(), o.getSellerId(), o.getStatus());
    }
}
