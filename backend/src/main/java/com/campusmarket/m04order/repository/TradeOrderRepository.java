package com.campusmarket.m04order.repository;

import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.entity.OrderStatus;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** Owns access to trade_order only; cross-module item/user data stays in their services. */
@Repository
public class TradeOrderRepository {
    private final JdbcTemplate jdbc;
    private final TradeOrderRowMapper rowMapper = new TradeOrderRowMapper();

    public TradeOrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Local test schema generates a BIGINT key; the team ID policy is pending review. */
    public long insert(TradeOrder order) {
        Objects.requireNonNull(order, "order");
        GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    TradeOrderJdbcSchema.INSERT, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, order.getItemId());
            statement.setString(2, order.getItemTitleSnapshot());
            statement.setBigDecimal(3, order.getItemPriceSnapshot());
            statement.setString(4, order.getItemCoverSnapshot());
            statement.setLong(5, order.getBuyerId());
            statement.setLong(6, order.getSellerId());
            statement.setString(7, order.getStatus().getValue());
            setTime(statement, 8, order.getAppointTime());
            statement.setString(9, order.getAppointPlace());
            setTime(statement, 10, order.getAgreedAt());
            setTime(statement, 11, order.getBuyerConfirmedAt());
            setTime(statement, 12, order.getSellerConfirmedAt());
            setTime(statement, 13, order.getCompletedAt());
            if (order.getCancelBy() == null) {
                statement.setNull(14, java.sql.Types.VARCHAR);
            } else {
                statement.setString(14, order.getCancelBy().getValue());
            }
            statement.setString(15, order.getCancelReason());
            setTime(statement, 16, order.getCancelledAt());
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Insert did not return an order ID");
        }
        return key.longValue();
    }

    public boolean hasPendingForUpdate(long itemId, long buyerId) {
        return !jdbc.query(TradeOrderJdbcSchema.FIND_PENDING_FOR_UPDATE, (rs, row) -> rs.getLong(1),
                itemId, buyerId, "pending_confirm").isEmpty();
    }

    public Optional<TradeOrder> findById(long id) {
        return jdbc.query(TradeOrderJdbcSchema.FIND_BY_ID, rowMapper, id).stream().findFirst();
    }

    /** Unlocked candidates; a caller must revalidate after locking. */
    public List<TradeOrder> findActiveForUser(long userId) {
        if (userId < 1) throw new IllegalArgumentException("userId must be positive");
        return jdbc.query(TradeOrderJdbcSchema.FIND_ACTIVE_FOR_USER, rowMapper,
                userId, userId, OrderStatus.PENDING_CONFIRM.getValue(), OrderStatus.PENDING_TRADE.getValue());
    }

    /** Read-only cursor candidates for D; does not lock or change orders. */
    public List<Long> findCompletedBefore(LocalDateTime cutoff, long afterId, int limit) {
        if (cutoff == null || afterId < 0 || limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("cutoff, nonnegative cursor and limit 1..1000 are required");
        }
        return jdbc.queryForList(TradeOrderJdbcSchema.FIND_COMPLETED_BEFORE, Long.class,
                OrderStatus.COMPLETED.getValue(), Timestamp.valueOf(cutoff), afterId, limit);
    }

    public boolean hasRelatedOrder(long itemId, long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(TradeOrderJdbcSchema.HAS_RELATED_ORDER,
                Boolean.class, itemId, userId, userId));
    }

    /** Unlocked locator only; caller must lock the item, then reload the order FOR UPDATE. */
    public Optional<Long> findItemIdByOrderId(long orderId) {
        return jdbc.query(TradeOrderJdbcSchema.FIND_ITEM_ID,
                (rs, row) -> rs.getLong("item_id"), orderId).stream().findFirst();
    }

    public Optional<TradeOrder> findByIdForUpdate(long orderId) {
        return jdbc.query(TradeOrderJdbcSchema.FIND_BY_ID_FOR_UPDATE,
                rowMapper, orderId).stream().findFirst();
    }

    /** Caller holds the item lock before collecting and individually locking IDs. */
    public List<Long> findPendingIdsForItem(long itemId) {
        return jdbc.queryForList(TradeOrderJdbcSchema.FIND_PENDING_IDS_FOR_ITEM, Long.class,
                itemId, OrderStatus.PENDING_CONFIRM.getValue());
    }

    public List<Long> findPendingTradeItemIds(long sellerId) {
        return jdbc.queryForList(TradeOrderJdbcSchema.FIND_PENDING_TRADE_ITEM_IDS, Long.class,
                sellerId, com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue());
    }

    public boolean acceptPending(long orderId, LocalDateTime agreedAt) {
        return jdbc.update(TradeOrderJdbcSchema.ACCEPT_PENDING,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue(),
                Timestamp.valueOf(agreedAt), orderId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM.getValue()) == 1;
    }

    public boolean rejectPending(long orderId) {
        return jdbc.update(TradeOrderJdbcSchema.REJECT_PENDING,
                com.campusmarket.m04order.entity.OrderStatus.REJECTED.getValue(), orderId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM.getValue()) == 1;
    }

    public List<TradeOrder> closeOtherPending(long itemId, long acceptedOrderId, String reason, LocalDateTime cancelledAt) {
        List<TradeOrder> candidates = jdbc.query(TradeOrderJdbcSchema.FIND_OTHER_PENDING_FOR_ITEM_UPDATE,
                rowMapper, itemId, acceptedOrderId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM.getValue());
        return closePendingCandidates(candidates, reason, cancelledAt);
    }
    /** Current locking read; the caller must already hold the item lock. */
    public List<TradeOrder> findPendingForItemForUpdate(long itemId) {
        return jdbc.query(TradeOrderJdbcSchema.FIND_PENDING_FOR_ITEM_UPDATE, rowMapper,
                itemId, OrderStatus.PENDING_CONFIRM.getValue());
    }

    /** B must lock the item first and call this in its withdrawal transaction. */
    public List<TradeOrder> closePendingForItem(long itemId, String reason, LocalDateTime cancelledAt) {
        List<TradeOrder> candidates = jdbc.query(TradeOrderJdbcSchema.FIND_PENDING_FOR_ITEM_UPDATE,
                rowMapper, itemId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM.getValue());
        return closePendingCandidates(candidates, reason, cancelledAt);
    }

    private List<TradeOrder> closePendingCandidates(List<TradeOrder> candidates, String reason,
                                                    LocalDateTime cancelledAt) {
        var closed = new java.util.ArrayList<TradeOrder>();
        for (TradeOrder order : candidates) {
            int changed = jdbc.update(TradeOrderJdbcSchema.CANCEL,
                    com.campusmarket.m04order.entity.OrderStatus.CANCELLED.getValue(),
                    com.campusmarket.m04order.entity.CancelBy.SYSTEM.getValue(), reason,
                    Timestamp.valueOf(cancelledAt), order.getId(),
                    com.campusmarket.m04order.entity.OrderStatus.PENDING_CONFIRM.getValue());
            if (changed == 1) {
                order.setStatus(com.campusmarket.m04order.entity.OrderStatus.CANCELLED);
                order.setCancelBy(com.campusmarket.m04order.entity.CancelBy.SYSTEM);
                order.setCancelReason(reason);
                order.setCancelledAt(cancelledAt);
                closed.add(order);
            }
        }
        return List.copyOf(closed);
    }

    public boolean cancel(long orderId, com.campusmarket.m04order.entity.OrderStatus expected,
                          com.campusmarket.m04order.entity.CancelBy source, String reason,
                          LocalDateTime cancelledAt) {
        return jdbc.update(TradeOrderJdbcSchema.CANCEL,
                com.campusmarket.m04order.entity.OrderStatus.CANCELLED.getValue(),
                source.getValue(), reason, Timestamp.valueOf(cancelledAt), orderId, expected.getValue()) == 1;
    }

    public boolean confirmBuyer(long orderId, LocalDateTime confirmedAt) {
        return jdbc.update(TradeOrderJdbcSchema.CONFIRM_BUYER, Timestamp.valueOf(confirmedAt),
                orderId, com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue()) == 1;
    }

    public boolean confirmSeller(long orderId, LocalDateTime confirmedAt) {
        return jdbc.update(TradeOrderJdbcSchema.CONFIRM_SELLER, Timestamp.valueOf(confirmedAt),
                orderId, com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue()) == 1;
    }

    public boolean completeIfBothConfirmed(long orderId, LocalDateTime completedAt) {
        return jdbc.update(TradeOrderJdbcSchema.COMPLETE_BOTH,
                com.campusmarket.m04order.entity.OrderStatus.COMPLETED.getValue(),
                Timestamp.valueOf(completedAt), orderId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue()) == 1;
    }
    public List<DueOrder> findDueAfter(LocalDateTime cutoff, DueOrder after, int limit) {
        if (cutoff == null || limit < 1) {
            throw new IllegalArgumentException("cutoff and positive limit are required");
        }
        var mapper = (org.springframework.jdbc.core.RowMapper<DueOrder>) (rs, row) ->
                new DueOrder(rs.getLong("id"), rs.getObject("appoint_time", LocalDateTime.class));
        if (after == null) {
            return jdbc.query(TradeOrderJdbcSchema.DUE_FIRST, mapper,
                    com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue(),
                    Timestamp.valueOf(cutoff), limit);
        }
        return jdbc.query(TradeOrderJdbcSchema.DUE_AFTER, mapper,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue(),
                Timestamp.valueOf(cutoff), Timestamp.valueOf(after.appointTime()),
                Timestamp.valueOf(after.appointTime()), after.id(), limit);
    }

    public boolean completeDue(long orderId, LocalDateTime completedAt, LocalDateTime cutoff) {
        return jdbc.update(TradeOrderJdbcSchema.COMPLETE_DUE,
                com.campusmarket.m04order.entity.OrderStatus.COMPLETED.getValue(),
                Timestamp.valueOf(completedAt), orderId,
                com.campusmarket.m04order.entity.OrderStatus.PENDING_TRADE.getValue(),
                Timestamp.valueOf(cutoff)) == 1;
    }

    public record DueOrder(long id, LocalDateTime appointTime) {}
    /** One-based page and pageSize 1..100 are provisional API limits. */
    public List<TradeOrder> findByBuyerId(long buyerId, int page, int pageSize) {
        return page(TradeOrderJdbcSchema.FIND_BY_BUYER, buyerId, page, pageSize);
    }

    /** One-based page and pageSize 1..100 are provisional API limits. */
    public List<TradeOrder> findBySellerId(long sellerId, int page, int pageSize) {
        return page(TradeOrderJdbcSchema.FIND_BY_SELLER, sellerId, page, pageSize);
    }

    public long countByBuyerId(long buyerId) {
        return jdbc.queryForObject(TradeOrderJdbcSchema.COUNT_BY_BUYER, Long.class, buyerId);
    }

    public long countBySellerId(long sellerId) {
        return jdbc.queryForObject(TradeOrderJdbcSchema.COUNT_BY_SELLER, Long.class, sellerId);
    }
    private List<TradeOrder> page(String sql, long userId, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("page must be >= 1 and pageSize must be 1..100");
        }
        long offset = ((long) page - 1) * pageSize;
        return jdbc.query(sql, rowMapper, userId, pageSize, offset);
    }

    private static void setTime(PreparedStatement statement, int position, LocalDateTime value)
            throws SQLException {
        if (value == null) {
            statement.setNull(position, java.sql.Types.TIMESTAMP);
        } else {
            statement.setTimestamp(position, Timestamp.valueOf(value));
        }
    }
}
