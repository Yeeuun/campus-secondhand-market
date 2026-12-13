package com.campusmarket.m08admin.repository;

import com.campusmarket.m08admin.dto.AuditLogView;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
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

    public long count() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class);
        return count == null ? 0 : count;
    }

    public List<AuditLogView> findPage(int limit, int offset) {
        return jdbcTemplate.query(
                "SELECT id, actor_id, target_type, target_id, action, reason, created_at "
                        + "FROM audit_log ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    long actorId = rs.getLong("actor_id");
                    String targetType = rs.getString("target_type");
                    long targetId = rs.getLong("target_id");
                    return new AuditLogView(
                            rs.getLong("id"), actorId, "管理员 #" + actorId, rs.getString("action"),
                            targetType, targetId, targetType + " #" + targetId, rs.getString("reason"),
                            rs.getTimestamp("created_at").toLocalDateTime());
                },
                limit,
                offset);
    }
}
