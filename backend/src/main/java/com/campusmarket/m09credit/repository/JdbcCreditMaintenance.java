package com.campusmarket.m09credit.repository;

import com.campusmarket.integration.abcd.support.BusinessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** All locks join the scoring/backfill transaction. MySQL readers share the lock until commit. */
@Repository
public class JdbcCreditMaintenance {
    private final JdbcTemplate jdbc;
    public JdbcCreditMaintenance(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public record State(boolean paused, long lastReviewId) {}
    public State state() {
        return jdbc.queryForObject("SELECT paused,last_review_id FROM credit_maintenance WHERE id=1",
                (r,n)->new State(r.getBoolean(1),r.getLong(2)));
    }
    public State lock(boolean exclusive) {
        return jdbc.execute((ConnectionCallback<State>) connection -> {
            boolean mysql="MySQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
            String suffix=exclusive || !mysql ? " FOR UPDATE" : " FOR SHARE";
            try(var statement=connection.prepareStatement("SELECT paused,last_review_id FROM credit_maintenance WHERE id=1"+suffix);
                var rows=statement.executeQuery()) {
                if(!rows.next()) throw new IllegalStateException("Apply M09 V016 before enabling scoring");
                return new State(rows.getBoolean(1),rows.getLong(2));
            }
        });
    }
    public void requireOnline() {
        if(lock(false).paused()) throw new BusinessException(503,"CREDIT_BACKFILL_IN_PROGRESS","信誉分正在历史回填，请稍后重试");
    }
    public State requireBackfill() {
        jdbc.queryForObject("SELECT id FROM credit_backfill_lock WHERE id=1 FOR UPDATE",Integer.class);
        // The page mutex prevents any other page from clearing paused or advancing its cursor.
        // Do not lock the online gate here: callers must be able to observe paused while this page runs.
        var state=state();
        if(!state.paused()) throw BusinessException.conflict("CREDIT_BACKFILL_NOT_STARTED","请先启动历史回填");
        return state;
    }
    public void save(boolean paused,long cursor) {
        jdbc.update("UPDATE credit_maintenance SET paused=?,last_review_id=? WHERE id=1",paused,cursor);
    }
}
