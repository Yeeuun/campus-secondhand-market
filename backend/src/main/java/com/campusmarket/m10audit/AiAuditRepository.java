package com.campusmarket.m10audit;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class AiAuditRepository {
    private final JdbcTemplate jdbc;

    AiAuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean reserve(AiAuditIntake.Target target, long targetId, String sourceKey, LocalDateTime submittedAt) {
        try {
            jdbc.update("""
                    INSERT INTO ai_audit_record (target_type, target_id, source_key, created_at, status)
                    VALUES (?, ?, ?, ?, 'pending')
                    """, target.name(), targetId, sourceKey, submittedAt);
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    boolean store(AiAuditIntake.Target target, long targetId, String sourceKey,
                  LocalAuditModel.Result result, String failureSummary) {
        return jdbc.update("""
                UPDATE ai_audit_record SET risk_level = ?, risk_points = ?, summary = ?, suggestion = ?, status = ?, risk_delivery_due_at = ?
                WHERE target_type = ? AND target_id = ? AND source_key = ? AND status = 'pending'
                """,
                result == null ? null : result.riskLevel(), result == null ? null : result.riskPoints(),
                result == null ? failureSummary : result.summary(),
                result == null ? "manual_review" : result.suggestion(), result == null ? "degraded" : "success",
                target == AiAuditIntake.Target.conversation && result != null && "high".equals(result.riskLevel())
                        ? LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")) : null,
                target.name(), targetId, sourceKey) == 1;
    }

    record RiskDelivery(long id, long conversationId, String sourceKey) {}

    List<RiskDelivery> dueRiskDeliveries(LocalDateTime now) {
        return jdbc.query("""
                SELECT id, target_id, source_key FROM ai_audit_record
                WHERE risk_delivery_due_at <= ?
                ORDER BY risk_delivery_due_at, id LIMIT 50
                """, (rs, n) -> new RiskDelivery(rs.getLong("id"), rs.getLong("target_id"), rs.getString("source_key")), now);
    }

    void rescheduleRiskDelivery(long id, LocalDateTime notBefore) {
        jdbc.update("UPDATE ai_audit_record SET risk_delivery_due_at = ? WHERE id = ? AND risk_delivery_due_at IS NOT NULL",
                notBefore, id);
    }

    void recoverExpired(LocalDateTime cutoff) {
        jdbc.update("""
                UPDATE ai_audit_record SET status = 'degraded', suggestion = 'manual_review',
                    summary = '预审未按时完成，请人工复核。'
                WHERE status = 'pending' AND created_at < ?
                """, cutoff);
    }

    List<AiAuditRecord> list() {
        return jdbc.query("""
                SELECT id, target_type, target_id, risk_level, risk_points, summary, suggestion,
                       status, created_at, reviewed_by, review_decision
                FROM ai_audit_record current_record
                WHERE target_type <> 'item' OR NOT EXISTS (
                    SELECT 1 FROM ai_audit_record newer
                    WHERE newer.target_type = 'item' AND newer.target_id = current_record.target_id
                      AND (newer.created_at > current_record.created_at
                           OR (newer.created_at = current_record.created_at AND newer.id > current_record.id))
                )
                ORDER BY CASE WHEN reviewed_by IS NULL THEN 0 ELSE 1 END,
                         CASE risk_level WHEN 'high' THEN 0 WHEN 'medium' THEN 1 WHEN 'low' THEN 2 ELSE 3 END,
                         created_at DESC, id DESC
                """, (rs, n) -> new AiAuditRecord(rs.getLong("id"), rs.getString("target_type"),
                rs.getLong("target_id"), rs.getString("risk_level"), rs.getString("risk_points"),
                rs.getString("summary"), rs.getString("suggestion"), rs.getString("status"),
                rs.getObject("created_at", LocalDateTime.class), rs.getObject("reviewed_by", Long.class),
                rs.getString("review_decision")));
    }

    List<AiAuditRecord> history(AiAuditIntake.Target target, long targetId) {
        return jdbc.query("""
                SELECT id, target_type, target_id, risk_level, risk_points, summary, suggestion,
                       status, created_at, reviewed_by, review_decision
                FROM ai_audit_record WHERE target_type = ? AND target_id = ?
                ORDER BY created_at DESC, id DESC LIMIT 50
                """, (rs, n) -> new AiAuditRecord(rs.getLong("id"), rs.getString("target_type"),
                rs.getLong("target_id"), rs.getString("risk_level"), rs.getString("risk_points"),
                rs.getString("summary"), rs.getString("suggestion"), rs.getString("status"),
                rs.getObject("created_at", LocalDateTime.class), rs.getObject("reviewed_by", Long.class),
                rs.getString("review_decision")), target.name(), targetId);
    }

    boolean review(long id, long actor, String decision) {
        return jdbc.update("""
                UPDATE ai_audit_record SET reviewed_by = ?, review_decision = ?
                WHERE id = ? AND reviewed_by IS NULL AND target_type = 'conversation' AND status <> 'pending'
                """, actor, decision, id) == 1;
    }
}
