package com.campusmarket.m11notification;

import java.time.Instant;
import java.util.List;

public final class NotificationViews {
    private NotificationViews() {}
    public record Notification(long id, String type, String title, String content, String refType,
                               long refId, boolean isRead, Instant createdAt) {}
    public record Page(List<Notification> items, Long nextBeforeId, long unreadCount) {}
}
