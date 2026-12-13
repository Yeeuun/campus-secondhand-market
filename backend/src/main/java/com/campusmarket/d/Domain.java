package com.campusmarket.d;

import java.time.LocalDateTime;
import java.util.List;

public final class Domain {
    private Domain() {}
    public record Order(long id, long itemId, long buyerId, long sellerId, String status, LocalDateTime completedAt) {
        public boolean involves(long userId) { return buyerId == userId || sellerId == userId; }
        public long recipient(long userId) { return buyerId == userId ? sellerId : buyerId; }
    }
    public record Review(long id, long orderId, long itemId, long fromUserId, long toUserId,
                         String level, String content, List<String> images, boolean isAutoGood, LocalDateTime createdAt) {}
    public record Report(long id, long reporterId, String targetType, long targetId, Long orderId,
                         String reason, String description, String status, String resolution,
                         LocalDateTime createdAt, LocalDateTime updatedAt) {}
    public record Page<T>(List<T> items, long total) {}
    public record ReviewInput(Long orderId, String level, String content, List<String> images) {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void rejectUnknown(String name,Object value) { throw BusinessException.invalid("请求含未约定字段："+name); }
    }
    public record ReportInput(String targetType, Long targetId, Long orderId, String reason, String description) {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void rejectUnknown(String name,Object value) { throw BusinessException.invalid("请求含未约定字段："+name); }
    }
    public record Eligibility(long orderId, boolean canReview, String reason, LocalDateTime deadline, Review review) {}
    public record Envelope<T>(String code, String message, T data) {
        public static <T> Envelope<T> ok(T data) { return new Envelope<>("OK", "操作成功", data); }
    }
}
