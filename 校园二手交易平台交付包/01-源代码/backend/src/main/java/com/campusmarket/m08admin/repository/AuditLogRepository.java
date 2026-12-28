package com.campusmarket.m08admin.repository;

import com.campusmarket.m08admin.dto.AuditLogView;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogRepository {
    private final JdbcTemplate jdbcTemplate;

    public AuditLogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void append(long actorId, String targetType, long targetId, String action, String reason) {
        jdbcTemplate.update(
                "INSERT INTO audit_log (actor_id, target_type, target_id, action, reason) VALUES (?, ?, ?, ?, ?)",
                actorId, targetType, targetId, action, reason);
    }

    public void appendBan(long actorId, long userId, String action, String reason, String detailJson) {
        var key = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO audit_log (actor_id, target_type, target_id, action, reason) VALUES (?, 'user', ?, ?, ?)",
                    new String[]{"id"});
            statement.setLong(1, actorId);
            statement.setLong(2, userId);
            statement.setString(3, action);
            statement.setString(4, reason);
            return statement;
        }, key);
        jdbcTemplate.update("INSERT INTO audit_log_detail (audit_id, detail_json) VALUES (?, ?)",
                key.getKey().longValue(), detailJson);
    }

    public long count() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class);
        return count == null ? 0 : count;
    }

    public List<AuditLogView> findPage(int limit, int offset) {
        return jdbcTemplate.query(
                "SELECT log.id, log.actor_id, log.target_type, log.target_id, log.action, log.reason, "
                        + "detail.detail_json, log.created_at FROM audit_log log "
                        + "LEFT JOIN audit_log_detail detail ON detail.audit_id = log.id "
                        + "ORDER BY log.created_at DESC, log.id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    long actorId = rs.getLong("actor_id");
                    String targetType = rs.getString("target_type");
                    long targetId = rs.getLong("target_id");
                    return new AuditLogView(
                            rs.getLong("id"), actorId, "管理员 #" + actorId, rs.getString("action"),
                            targetType, targetId, targetType + " #" + targetId, rs.getString("reason"),
                            rs.getString("detail_json"),
                            rs.getTimestamp("created_at").toLocalDateTime());
                },
                limit,
                offset);
    }
}
