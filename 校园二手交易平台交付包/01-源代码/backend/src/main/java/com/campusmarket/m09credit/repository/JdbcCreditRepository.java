package com.campusmarket.m09credit.repository;

import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m09credit.entity.CreditLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.dao.DuplicateKeyException;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class JdbcCreditRepository {
    private final JdbcTemplate jdbc;
    public JdbcCreditRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private final RowMapper<CreditLog> mapper = (r, n) -> new CreditLog(r.getLong("id"), r.getLong("user_id"),
        r.getInt("delta"), r.getInt("balance"), r.getInt("requested_delta"), r.getString("reason_type"),
        r.getLong("ref_id"), r.getBoolean("is_void"), r.getTimestamp("created_at").toLocalDateTime());

    public CreditLog find(String source, long refId) {
        // Current read is important when a request waited on the account lock under MySQL RR.
        return jdbc.query("SELECT * FROM credit_score_log WHERE source_type=? AND ref_id=? FOR UPDATE",
            mapper, source, refId).stream().findFirst().orElse(null);
    }
    public boolean append(long user, int delta, int balance, int requested, String reason, String source, long ref, LocalDateTime now) {
        // Do not SELECT FOR UPDATE an absent source key: MySQL RR gap locks can deadlock
        // unrelated users' inserts. The unique constraint arbitrates retries atomically.
        try {
            jdbc.update("INSERT INTO credit_score_log(user_id,delta,balance,requested_delta,reason_type,source_type,ref_id,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?)",
                user, delta, balance, requested, reason, source, ref, now, now);
            return true;
        } catch (DuplicateKeyException duplicate) { return false; }
    }
    public void voidReview(long reviewId, LocalDateTime now) {
        jdbc.update("UPDATE credit_score_log SET is_void=TRUE,updated_at=? WHERE source_type='review' AND ref_id=?", now, reviewId);
    }
    public List<CreditLog> activeEvents(long user) {
        return jdbc.query("SELECT * FROM credit_score_log WHERE user_id=? AND is_void=FALSE AND source_type<>'hide' ORDER BY id FOR UPDATE", mapper, user);
    }
    public Page<CreditLog> list(long user, int size, int offset) {
        return new Page<>(jdbc.query("SELECT * FROM credit_score_log WHERE user_id=? ORDER BY id DESC LIMIT ? OFFSET ?", mapper, user, size, offset),
            jdbc.queryForObject("SELECT COUNT(*) FROM credit_score_log WHERE user_id=?", Long.class, user));
    }
    public record ReplayEvent(int delta,int balance,int weight,String source,boolean voided) {}
    public List<ReplayEvent> reconciliationEvents(long user) {
        return jdbc.query("SELECT delta,balance,requested_delta,source_type,is_void FROM credit_score_log WHERE user_id=? ORDER BY id",
                (r,n)->new ReplayEvent(r.getInt(1),r.getInt(2),r.getInt(3),r.getString(4),r.getBoolean(5)),user);
    }
    public boolean hasDuplicateSources(long user) {
        return !jdbc.queryForList("SELECT source_type,ref_id FROM credit_score_log WHERE user_id=? GROUP BY source_type,ref_id HAVING COUNT(*)>1",user).isEmpty();
    }
}
