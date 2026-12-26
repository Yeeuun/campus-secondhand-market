package com.campusmarket.m04order.service;

import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.dto.CreateOrderResponse;
import com.campusmarket.m04order.dto.OrderListResponse;
import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m04order.dto.OrderSummary;
import com.campusmarket.m04order.dto.OrderDetail;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderApplicationService {
    private final OrderIdentityPort identity;
    private final OrderItemPort items;
    private final TradeOrderRepository orders;
    private final OrderLockingService locking;
    private final OrderNoticePort notices;
    private final OrderConversationPort conversations;
    private final OrderBlockPort blocks;

    public OrderApplicationService(OrderIdentityPort identity, OrderItemPort items,
                                   TradeOrderRepository orders, OrderLockingService locking,
                                   OrderNoticePort notices, OrderConversationPort conversations, OrderBlockPort blocks) {
        this.identity = identity;
        this.items = items;
        this.orders = orders;
        this.locking = locking;
        this.notices = notices;
        this.conversations = conversations;
        this.blocks = blocks;
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public CreateOrderResponse create(CreateOrderRequest request) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                && !Integer.valueOf(java.sql.Connection.TRANSACTION_READ_COMMITTED).equals(
                        org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw new IllegalStateException("Order creation requires an explicit READ_COMMITTED transaction");
        long buyerId = currentUserId();
        OrderAppointmentRules.validateForCreation(request.appointTime(), request.appointPlace(), now());
        // Item lock must be the first database row lock in the order creation transaction.
        OrderItemPort.LockedItem item = items.lockById(request.itemId());
        if (item == null) {
            throw new OrderItemNotFoundException();
        }
        if (item.sellerId() == buyerId) {
            throw new SelfPurchaseException();
        }
        if (!"on_sale".equals(item.status())) {
            throw new OrderConflictException("Item is not on sale");
        }
        if (item.title() == null || item.title().isBlank() || item.price() == null
                || item.cover() == null || item.cover().isBlank()) {
            throw new OrderConflictException("Item snapshot is incomplete");
        }
        OrderAppointmentRules.validateForCreation(request.appointTime(), request.appointPlace(), now());
        if (orders.hasPendingForUpdate(item.itemId(), buyerId)) {
            throw new DuplicatePendingException();
        }
        identity.lockAndRequireActiveAccounts(List.of(buyerId, item.sellerId()));
        requireUnblocked(buyerId, item.sellerId());
        if (!conversations.hasConversation(item.itemId(), buyerId, item.sellerId())) {
            throw new ConversationRequiredException();
        }
        TradeOrder order = new TradeOrder();
        order.setItemId(item.itemId());
        order.setItemTitleSnapshot(item.title());
        order.setItemPriceSnapshot(item.price());
        order.setItemCoverSnapshot(item.cover());
        order.setBuyerId(buyerId);
        order.setSellerId(item.sellerId());
        order.setStatus(OrderStatus.PENDING_CONFIRM);
        order.setAppointTime(request.appointTime());
        order.setAppointPlace(request.appointPlace());
        long orderId = orders.insert(order);
        notice(orderId, order, item.sellerId(), OrderNoticeEventType.ORDER_CREATED);
        return new CreateOrderResponse(orderId, OrderStatus.PENDING_CONFIRM.getValue());
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public OrderDecisionResponse accept(long orderId) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                && !Integer.valueOf(java.sql.Connection.TRANSACTION_READ_COMMITTED).equals(
                        org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw new IllegalStateException("Order acceptance requires an explicit READ_COMMITTED transaction");
        long sellerId = currentUserId();
        if (orderId < 1) throw new IllegalArgumentException("Invalid order ID");
        long itemId = orders.findItemIdByOrderId(orderId).orElseThrow(OrderNotFoundException::new);
        var item = items.lockById(itemId);
        if (item == null) throw new OrderConflictException("Order item disappeared");
        var ids = new java.util.TreeSet<>(orders.findPendingIdsForItem(itemId));
        ids.add(orderId);
        var lockedOrders = new java.util.ArrayList<TradeOrder>();
        TradeOrder target = null;
        for (long id : ids) {
            var order = orders.findByIdForUpdate(id).orElseThrow(OrderNotFoundException::new);
            if (order.getItemId() != itemId || order.getSellerId() != item.sellerId())
                throw new OrderConflictException("Order item or seller changed");
            if (id == orderId) target = order;
            else if (order.getStatus() == OrderStatus.PENDING_CONFIRM) lockedOrders.add(order);
        }
        if (target == null) throw new OrderNotFoundException();
        OrderParticipantRules.requireAccept(sellerId, target.getSellerId());
        if (!"on_sale".equals(item.status())) {
            throw new OrderConflictException("Item is not on sale");
        }
        LocalDateTime acceptedAt = now();
        try {
            OrderStateRules.accept(target.getStatus());
            OrderAppointmentRules.validateForAcceptance(target.getAppointTime(), acceptedAt);
        } catch (IllegalStateException exception) {
            throw new OrderConflictException(exception.getMessage());
        }
        var userIds = new java.util.TreeSet<Long>();
        userIds.add(sellerId); userIds.add(target.getBuyerId());
        lockedOrders.forEach(order -> userIds.add(order.getBuyerId()));
        identity.lockAccountsAndRequireActive(userIds, List.of(sellerId, target.getBuyerId()));
        requireUnblocked(target.getBuyerId(), sellerId);
        if (!orders.acceptPending(orderId, acceptedAt)) {
            throw new OrderConflictException("Order status changed");
        }
        items.markSold(itemId);
        var commands = new java.util.ArrayList<OrderNoticeCommand>();
        commands.add(new OrderNoticeCommand(orderId,itemId,target.getBuyerId(),target.getSellerId(),target.getBuyerId(),OrderNoticeEventType.ORDER_ACCEPTED));
        var closedAt = now();
        for (TradeOrder other : lockedOrders) {
            if (!orders.cancel(other.getId(), OrderStatus.PENDING_CONFIRM, CancelBy.SYSTEM, "同商品的其他申请已成交", closedAt))
                throw new OrderConflictException("Order status changed");
            commands.add(new OrderNoticeCommand(other.getId(),itemId,other.getBuyerId(),other.getSellerId(),other.getBuyerId(),OrderNoticeEventType.OTHER_REQUEST_CLOSED));
        }
        notices.sendOrderNotices(commands);
        return new OrderDecisionResponse(orderId, OrderStatus.PENDING_TRADE.getValue());
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public OrderDecisionResponse reject(long orderId) {
        long sellerId = currentUserId();
        OrderLockingService.LockedOrder locked = locking.lock(orderId);
        OrderParticipantRules.requireReject(sellerId, locked.order().getSellerId());
        lockParticipants(locked.order(), sellerId);
        try {
            OrderStateRules.reject(locked.order().getStatus());
        } catch (IllegalStateException exception) {
            throw new OrderConflictException(exception.getMessage());
        }
        if (!orders.rejectPending(orderId)) {
            throw new OrderConflictException("Order status changed");
        }
        notice(orderId, locked.order(), locked.order().getBuyerId(), OrderNoticeEventType.ORDER_REJECTED);
        return new OrderDecisionResponse(orderId, OrderStatus.REJECTED.getValue());
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public OrderDecisionResponse cancel(long orderId) {
        long actorId = currentUserId();
        OrderLockingService.LockedOrder locked = locking.lock(orderId);
        TradeOrder order = locked.order();
        OrderParticipantRules.requireCancel(actorId, order.getBuyerId(), order.getSellerId());
        lockParticipants(order, actorId);
        try {
            OrderStateRules.cancel(order.getStatus());
        } catch (IllegalStateException exception) {
            throw new OrderConflictException(exception.getMessage());
        }
        CancelBy source = actorId == order.getBuyerId() ? CancelBy.BUYER : CancelBy.SELLER;
        String reason = cancellationReason(source, order.getStatus());
        if (order.getStatus() == OrderStatus.PENDING_TRADE
                && !"sold".equals(locked.item().status())
                && !"off_shelf".equals(locked.item().status())) {
            throw new OrderConflictException("Item state does not match pending trade");
        }
        if (!orders.cancel(orderId, order.getStatus(), source, reason, now())) {
            throw new OrderConflictException("Order status changed");
        }
        if (order.getStatus() == OrderStatus.PENDING_TRADE && "sold".equals(locked.item().status())) {
            items.restoreOnSaleIfSold(locked.item().itemId());
        }
        notice(orderId, order, source == CancelBy.BUYER ? order.getSellerId() : order.getBuyerId(),
                source == CancelBy.BUYER ? OrderNoticeEventType.BUYER_CANCELLED
                        : OrderNoticeEventType.SELLER_CANCELLED);
        return new OrderDecisionResponse(orderId, OrderStatus.CANCELLED.getValue());
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public OrderDecisionResponse complete(long orderId) {
        long actorId = currentUserId();
        OrderLockingService.LockedOrder locked = locking.lock(orderId);
        TradeOrder order = locked.order();
        OrderParticipantRules.requireCompleteConfirmation(actorId, order.getBuyerId(), order.getSellerId());
        lockParticipants(order, actorId);
        boolean buyer = actorId == order.getBuyerId();
        if (order.getStatus() == OrderStatus.COMPLETED) {
            // Provisional idempotent response for the participant who already confirmed.
            if ((buyer ? order.getBuyerConfirmedAt() : order.getSellerConfirmedAt()) != null) {
                return new OrderDecisionResponse(orderId, OrderStatus.COMPLETED.getValue());
            }
            throw new OrderConflictException("Order has already completed");
        }
        if (order.getStatus() != OrderStatus.PENDING_TRADE) {
            throw new OrderConflictException("Order is not pending trade");
        }
        boolean buyerConfirmed = order.getBuyerConfirmedAt() != null;
        boolean sellerConfirmed = order.getSellerConfirmedAt() != null;
        boolean newlyConfirmed = false;
        LocalDateTime confirmedAt = now();
        if (buyer && !buyerConfirmed) {
            if (!orders.confirmBuyer(orderId, confirmedAt)) {
                throw new OrderConflictException("Buyer confirmation changed");
            }
            buyerConfirmed = true;
            newlyConfirmed = true;
        } else if (!buyer && !sellerConfirmed) {
            if (!orders.confirmSeller(orderId, confirmedAt)) {
                throw new OrderConflictException("Seller confirmation changed");
            }
            sellerConfirmed = true;
            newlyConfirmed = true;
        }
        if (buyerConfirmed && sellerConfirmed) {
            OrderStateRules.complete(order.getStatus());
            if (!orders.completeIfBothConfirmed(orderId, now())) {
                throw new OrderConflictException("Order completion changed");
            }
            noticeBoth(orderId, order, OrderNoticeEventType.ORDER_COMPLETED);
            return new OrderDecisionResponse(orderId, OrderStatus.COMPLETED.getValue());
        }
        if (newlyConfirmed) {
            long otherParty = buyer ? order.getSellerId() : order.getBuyerId();
            notice(orderId, order, otherParty, OrderNoticeEventType.ORDER_PARTY_CONFIRMED);
        }
        return new OrderDecisionResponse(orderId, OrderStatus.PENDING_TRADE.getValue());
    }
    @Transactional(readOnly = true)
    public OrderDetail detail(long orderId) {
        long userId = currentUserId();
        if (orderId < 1) throw new IllegalArgumentException("Invalid order ID");
        TradeOrder order = orders.findById(orderId).orElseThrow(OrderNotFoundException::new);
        OrderParticipantRules.requireView(userId, order.getBuyerId(), order.getSellerId());
        var names = identity.publicNicknames(List.of(order.getBuyerId(), order.getSellerId()));
        return new OrderDetail(order.getId(), order.getItemId(), order.getItemTitleSnapshot(),
                order.getItemPriceSnapshot(), order.getItemCoverSnapshot(), order.getBuyerId(), order.getSellerId(),
                order.getStatus().getValue(), order.getAppointTime(), order.getAppointPlace(), order.getCreatedAt(),
                order.getAgreedAt(), order.getBuyerConfirmedAt(), order.getSellerConfirmedAt(), order.getCompletedAt(),
                order.getCancelBy() == null ? null : order.getCancelBy().getValue(), order.getCancelReason(),
                order.getCancelledAt(), order.getUpdatedAt(), names.get(order.getBuyerId()), names.get(order.getSellerId()));
    }

    @Transactional(readOnly = true)
    public OrderListResponse list(String role, int page, int pageSize) {
        long userId = currentUserId();
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        List<TradeOrder> rows;
        long total;
        if ("buyer".equals(role)) {
            rows = orders.findByBuyerId(userId, page, pageSize);
            total = orders.countByBuyerId(userId);
        } else if ("seller".equals(role)) {
            rows = orders.findBySellerId(userId, page, pageSize);
            total = orders.countBySellerId(userId);
        } else {
            throw new IllegalArgumentException("role must be buyer or seller");
        }
        rows.forEach(row -> OrderParticipantRules.requireView(userId, row.getBuyerId(), row.getSellerId()));
        var participantIds = rows.stream().flatMap(row -> java.util.stream.Stream.of(row.getBuyerId(), row.getSellerId()))
                .distinct().toList();
        var names = identity.publicNicknames(participantIds);
        List<OrderSummary> summaries = rows.stream().map(row -> {
            return new OrderSummary(row.getId(), row.getItemId(), row.getItemTitleSnapshot(), row.getItemPriceSnapshot(), row.getItemCoverSnapshot(), row.getBuyerId(),
                    row.getSellerId(), row.getStatus().getValue(), row.getAppointTime(),
                    row.getAppointPlace(), row.getBuyerConfirmedAt(), row.getSellerConfirmedAt(),
                    names.get(row.getBuyerId()), names.get(row.getSellerId()));
        }).toList();
        return new OrderListResponse(summaries, total);
    }

    private void requireUnblocked(long buyer, long seller) {
        // M13 writers acquire the same account locks before changing user_block.
        if (blocks.isEitherBlocked(buyer, seller)) throw new OrderUserBlockedException();
    }

    private void lockParticipants(TradeOrder order, long actorId) {
        identity.lockAccountsAndRequireActive(List.of(order.getBuyerId(), order.getSellerId()), List.of(actorId));
    }

    private long currentUserId() {
        Long id = identity.currentUserId();
        if (id == null) {
            throw new OrderParticipantRules.MissingIdentityException();
        }
        return id;
    }

    private static LocalDateTime now() {
        return OrderBusinessClock.now();
    }

    private static String cancellationReason(CancelBy source, OrderStatus status) {
        String actor = source == CancelBy.BUYER ? "买家" : "卖家";
        return status == OrderStatus.PENDING_CONFIRM
                ? actor + "取消待确认申请"
                : actor + "取消线下交易";
    }

    private void notice(long orderId, TradeOrder order, long recipientId, OrderNoticeEventType event) {
        notices.sendOrderNotice(new OrderNoticeCommand(orderId, order.getItemId(), order.getBuyerId(),
                order.getSellerId(), recipientId, event));
    }

    private void noticeBoth(long orderId, TradeOrder order, OrderNoticeEventType event) {
        notice(orderId, order, order.getBuyerId(), event);
        notice(orderId, order, order.getSellerId(), event);
    }

    public static final class DuplicatePendingException extends RuntimeException {}
    public static final class OrderUserBlockedException extends RuntimeException {}
    public static final class OrderBlockUnavailableException extends RuntimeException {}
    public static final class ConversationRequiredException extends RuntimeException {}
    public static final class OrderItemNotFoundException extends RuntimeException {}
    public static final class OrderNotFoundException extends RuntimeException {}
    public static final class SelfPurchaseException extends RuntimeException {}
    public static final class AccountInactiveException extends RuntimeException {}
    public static final class OrderConflictException extends RuntimeException {
        public OrderConflictException(String message) { super(message); }
    }
}
