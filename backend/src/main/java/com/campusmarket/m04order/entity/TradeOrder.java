package com.campusmarket.m04order.entity;

import java.time.LocalDateTime;
import java.math.BigDecimal;

/**
 * M04 order data model for the team's Spring JDBC repository layer.
 * This class has no persistence annotations or ID generation policy yet.
 */
public class TradeOrder {
    // BIGINT order ID; generation strategy is pending team database review.
    private Long id;
    private Long itemId;
    private String itemTitleSnapshot;
    private BigDecimal itemPriceSnapshot;
    private String itemCoverSnapshot;
    private Long buyerId;
    private Long sellerId;
    private OrderStatus status;
    private LocalDateTime appointTime;
    private String appointPlace;
    private LocalDateTime agreedAt;
    // Provisional column names: buyer_confirmed_at and seller_confirmed_at.
    private LocalDateTime buyerConfirmedAt;
    private LocalDateTime sellerConfirmedAt;
    private LocalDateTime completedAt;
    private CancelBy cancelBy;
    private String cancelReason;
    private LocalDateTime cancelledAt;
    // Provisional audit fields; inclusion and database-managed values need review.
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public String getItemTitleSnapshot() { return itemTitleSnapshot; }
    public void setItemTitleSnapshot(String value) { itemTitleSnapshot = value; }
    public BigDecimal getItemPriceSnapshot() { return itemPriceSnapshot; }
    public void setItemPriceSnapshot(BigDecimal value) { itemPriceSnapshot = value; }
    public String getItemCoverSnapshot() { return itemCoverSnapshot; }
    public void setItemCoverSnapshot(String value) { itemCoverSnapshot = value; }
    public Long getBuyerId() { return buyerId; }
    public void setBuyerId(Long buyerId) { this.buyerId = buyerId; }
    public Long getSellerId() { return sellerId; }
    public void setSellerId(Long sellerId) { this.sellerId = sellerId; }
    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }
    public LocalDateTime getAppointTime() { return appointTime; }
    public void setAppointTime(LocalDateTime appointTime) { this.appointTime = appointTime; }
    public String getAppointPlace() { return appointPlace; }
    public void setAppointPlace(String appointPlace) { this.appointPlace = appointPlace; }
    public LocalDateTime getAgreedAt() { return agreedAt; }
    public void setAgreedAt(LocalDateTime agreedAt) { this.agreedAt = agreedAt; }
    public LocalDateTime getBuyerConfirmedAt() { return buyerConfirmedAt; }
    public void setBuyerConfirmedAt(LocalDateTime buyerConfirmedAt) { this.buyerConfirmedAt = buyerConfirmedAt; }
    public LocalDateTime getSellerConfirmedAt() { return sellerConfirmedAt; }
    public void setSellerConfirmedAt(LocalDateTime sellerConfirmedAt) { this.sellerConfirmedAt = sellerConfirmedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public CancelBy getCancelBy() { return cancelBy; }
    public void setCancelBy(CancelBy cancelBy) { this.cancelBy = cancelBy; }
    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
