package com.campusmarket.m04order.repository;

import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.springframework.jdbc.core.RowMapper;

final class TradeOrderRowMapper implements RowMapper<TradeOrder> {
    @Override
    public TradeOrder mapRow(ResultSet rs, int rowNum) throws SQLException {
        TradeOrder order = new TradeOrder();
        order.setId(rs.getLong("id"));
        order.setItemId(rs.getLong("item_id"));
        order.setItemTitleSnapshot(rs.getString("item_title_snapshot"));
        order.setItemPriceSnapshot(rs.getBigDecimal("item_price_snapshot"));
        order.setItemCoverSnapshot(rs.getString("item_cover_snapshot"));
        order.setBuyerId(rs.getLong("buyer_id"));
        order.setSellerId(rs.getLong("seller_id"));
        String statusValue = rs.getString("status");
        order.setStatus(Arrays.stream(OrderStatus.values())
                .filter(status -> status.getValue().equals(statusValue))
                .findFirst().orElseThrow(() -> new SQLException("Unknown order status")));
        order.setAppointTime(time(rs, "appoint_time"));
        order.setAppointPlace(rs.getString("appoint_place"));
        order.setAgreedAt(time(rs, "agreed_at"));
        order.setBuyerConfirmedAt(time(rs, "buyer_confirmed_at"));
        order.setSellerConfirmedAt(time(rs, "seller_confirmed_at"));
        order.setCompletedAt(time(rs, "completed_at"));
        String cancelBy = rs.getString("cancel_by");
        if (cancelBy != null) {
            order.setCancelBy(Arrays.stream(CancelBy.values())
                    .filter(source -> source.getValue().equals(cancelBy))
                    .findFirst().orElseThrow(() -> new SQLException("Unknown cancellation source")));
        }
        order.setCancelReason(rs.getString("cancel_reason"));
        order.setCancelledAt(time(rs, "cancelled_at"));
        order.setCreatedAt(time(rs, "created_at"));
        order.setUpdatedAt(time(rs, "updated_at"));
        return order;
    }

    private static LocalDateTime time(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, LocalDateTime.class);
    }

}
