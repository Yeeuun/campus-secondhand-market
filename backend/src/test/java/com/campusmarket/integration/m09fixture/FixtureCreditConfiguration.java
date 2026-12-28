package com.campusmarket.integration.m09fixture;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.integration.abcd.support.ActorPort;
import com.campusmarket.m09credit.service.CreditAccountPort;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.LocalDateTime;

@org.springframework.boot.test.context.TestConfiguration
public class FixtureCreditConfiguration {
    private static BusinessException missing() { return new BusinessException(503, "CREDIT_ADAPTER_REQUIRED", "请接入账号信誉字段与管理员信誉治理服务"); }
    @Bean @Profile("!demo & !test") @ConditionalOnMissingBean(CreditAccountPort.class)
    CreditAccountPort missingAccounts() {
        return new CreditAccountPort() {
            public int score(long id) { throw missing(); }
            public int lockScore(long id) { throw missing(); }
            public void saveScore(long id, int score) { throw missing(); }
            public java.util.List<Long> userIds(long after,int limit) { throw missing(); }
        };
    }
    @Bean @Profile("!demo & !test") @ConditionalOnMissingBean(CreditGovernancePort.class)
    CreditGovernancePort missingGovernance() {
        return new CreditGovernancePort() {
            public long requireAdmin(HttpServletRequest request) { throw missing(); }
            public void auditReviewHidden(long admin, long review, String reason, LocalDateTime now) { throw missing(); }
            public ConfirmedPenalty lockConfirmedPenalty(long report) { throw missing(); }
        };
    }
    /** Fixture adapters only. Production modules retain ownership of user and audit/report tables. */
    @Bean @Profile({"demo", "test"}) @ConditionalOnMissingBean(CreditAccountPort.class)
    CreditAccountPort demoAccounts(JdbcTemplate jdbc) {
        return new CreditAccountPort() {
            private int read(long id, boolean lock) {
                return jdbc.query("SELECT credit_score FROM `user` WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                    (r,n) -> r.getInt(1), id).stream().findFirst()
                    .orElseThrow(() -> new BusinessException(404, "USER_NOT_FOUND", "用户不存在"));
            }
            public int score(long id) { return read(id, false); }
            public int lockScore(long id) { return read(id, true); }
            public void saveScore(long id, int score) { jdbc.update("UPDATE `user` SET credit_score=? WHERE id=?", score, id); }
            public java.util.List<Long> userIds(long after,int limit) {
                return jdbc.queryForList("SELECT id FROM `user` WHERE id>? ORDER BY id LIMIT ?",Long.class,after,limit);
            }
        };
    }
    @Bean @Profile({"demo", "test"}) @ConditionalOnMissingBean(CreditGovernancePort.class)
    CreditGovernancePort demoGovernance(JdbcTemplate jdbc, ActorPort actors) {
        return new CreditGovernancePort() {
            public long requireAdmin(HttpServletRequest request) {
                long id = actors.requireUser(request);
                if (jdbc.queryForObject("SELECT COUNT(*) FROM demo_credit_admin WHERE user_id=?", Integer.class, id) != 1)
                    throw BusinessException.forbidden();
                return id;
            }
            public void auditReviewHidden(long admin, long review, String reason, LocalDateTime now) {
                jdbc.update("INSERT INTO audit_log(admin_id,action,target_id,reason,created_at,updated_at) VALUES(?,'hide_review',?,?,?,?)", admin, review, reason, now, now);
            }
            public ConfirmedPenalty lockConfirmedPenalty(long id) {
                // Explicit fixture adjudication, not a deduction guessed from free-form report text.
                return jdbc.query("SELECT p.user_id,p.reason_type,p.deduction FROM demo_credit_penalty p JOIN report r ON r.id=p.report_id WHERE p.report_id=? AND r.status='processed' FOR UPDATE",
                    (r,n) -> new ConfirmedPenalty(r.getLong(1),r.getString(2),r.getInt(3)), id).stream().findFirst()
                    .orElseThrow(() -> BusinessException.conflict("REPORT_NOT_EFFECTIVE", "举报尚无已生效信誉处罚裁决"));
            }
        };
    }
}
