package com.campusmarket.m06review.dto;


/** Order data supplied by M04's service; not an M06-owned database entity. */
public record OrderSnapshot(long id, long itemId, long buyerId, long sellerId, String status, java.time.LocalDateTime completedAt) {
    public boolean involves(long userId) { return buyerId == userId || sellerId == userId; }
    public long recipient(long userId) { return buyerId == userId ? sellerId : buyerId; }
}
