package com.campusmarket.m11notification;

import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {
    private final JdbcTemplate jdbc;
    public NotificationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public boolean insert(long userId, String type, String title, String content, String refType, long refId) {
        try {
            return jdbc.update("INSERT INTO user_notification(user_id,type,title,content,ref_type,ref_id) VALUES(?,?,?,?,?,?)",
                    userId, type, title, content, refType, refId) == 1;
        } catch (DuplicateKeyException duplicate) {
            // The database unique key is the cross-instance and concurrent deduplication boundary.
            return false;
        }
    }

    public List<NotificationViews.Notification> list(long userId, long beforeId, int limit) {
        return jdbc.query("SELECT id,type,title,content,ref_type,ref_id,is_read,created_at FROM user_notification "
                        + "WHERE user_id=? AND id<? ORDER BY id DESC LIMIT ?",
                (rs, row) -> new NotificationViews.Notification(rs.getLong("id"), rs.getString("type"),
                        rs.getString("title"), rs.getString("content"), rs.getString("ref_type"),
                        rs.getLong("ref_id"), rs.getBoolean("is_read"), rs.getTimestamp("created_at").toInstant()),
                userId, beforeId, limit);
    }

    public long unread(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_notification WHERE user_id=? AND is_read=0", Long.class, userId);
    }

    public boolean owns(long userId, long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_notification WHERE id=? AND user_id=?", Integer.class,
                id, userId) > 0;
    }

    public void read(long userId, long id) {
        jdbc.update("UPDATE user_notification SET is_read=1,updated_at=CURRENT_TIMESTAMP(6) "
                + "WHERE id=? AND user_id=? AND is_read=0", id, userId);
    }

    public int readAll(long userId) {
        return jdbc.update("UPDATE user_notification SET is_read=1,updated_at=CURRENT_TIMESTAMP(6) "
                + "WHERE user_id=? AND is_read=0", userId);
    }
}
