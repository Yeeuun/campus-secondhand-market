package com.campusmarket.m07report.repository;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m07report.entity.Report;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;

@Repository
public class JdbcReportRepository {
    private final JdbcTemplate jdbc;
    public JdbcReportRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private RowMapper<Report> mapper() { return (r,n)->new Report(r.getLong("id"),r.getLong("reporter_id"),r.getString("target_type"),r.getLong("target_id"),r.getObject("order_id",Long.class),r.getString("reason"),r.getString("description"),r.getString("status"),r.getString("resolution"),r.getTimestamp("created_at").toLocalDateTime(),r.getTimestamp("updated_at").toLocalDateTime()); }
    public void lockTarget(long actor, String type, long target) {
        jdbc.update("INSERT INTO report_guard(reporter_id,target_type,target_id) VALUES(?,?,?) ON DUPLICATE KEY UPDATE target_id=VALUES(target_id)",actor,type,target);
        jdbc.queryForList("SELECT reporter_id FROM report_guard WHERE reporter_id=? AND target_type=? AND target_id=? FOR UPDATE",actor,type,target);
    }
    public Report recent(long actor, String type, long target, LocalDateTime cutoff) {
        // Current read is required for concurrent submissions under MySQL REPEATABLE READ.
        return jdbc.query("SELECT * FROM report WHERE reporter_id=? AND target_type=? AND target_id=? AND created_at>? ORDER BY created_at DESC,id DESC LIMIT 1 FOR UPDATE",mapper(),actor,type,target,cutoff).stream().findFirst().orElse(null);
    }
    public Report insert(long actor, String type, long target, Long orderId, String reason, String description, LocalDateTime now) {
        jdbc.update("INSERT INTO report(reporter_id,target_type,target_id,order_id,reason,description,status,created_at,updated_at) VALUES(?,?,?,?,?,?,'pending',?,?)",actor,type,target,orderId,reason,description,now,now);
        return jdbc.query("SELECT * FROM report WHERE reporter_id=? AND target_type=? AND target_id=? ORDER BY id DESC LIMIT 1",mapper(),actor,type,target).get(0);
    }
    public Page<Report> list(String status, int size, int offset) {
        return new Page<>(jdbc.query("SELECT * FROM report WHERE status=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",mapper(),status,size,offset),jdbc.queryForObject("SELECT COUNT(*) FROM report WHERE status=?",Long.class,status));
    }
    public java.util.List<Report> findAll() {
        return jdbc.query("SELECT * FROM report ORDER BY created_at DESC,id DESC", mapper());
    }
    public Report findById(long id) {
        return jdbc.query("SELECT * FROM report WHERE id=?", mapper(), id).stream().findFirst().orElse(null);
    }
    public Report lockById(long id) {
        return jdbc.query("SELECT * FROM report WHERE id=? FOR UPDATE", mapper(), id).stream().findFirst().orElse(null);
    }
    public Report resolve(long id, String status, String resolution, LocalDateTime now) {
        if(jdbc.update("UPDATE report SET status=?,resolution=?,updated_at=? WHERE id=? AND status='pending'",status,resolution,now,id)==0) {
            if (jdbc.queryForObject("SELECT COUNT(*) FROM report WHERE id=?", Long.class, id) == 0) throw new BusinessException(404,"REPORT_NOT_FOUND","举报不存在");
            throw BusinessException.conflict("REPORT_STATE_CONFLICT", "举报已处理，请刷新后重试");
        }
        return jdbc.queryForObject("SELECT * FROM report WHERE id=?",mapper(),id);
    }
}
