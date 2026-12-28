package com.campusmarket.m01auth.repository;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VerificationCodeRepository {
    public record State(String digest, Instant expiresAt, Instant sentAt, int failures, boolean consumed) { }
    private final JdbcTemplate jdbc;
    public VerificationCodeRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    /** Must run within the caller's transaction. The unique email row serializes all operations. */
    public State lock(String email) {
        jdbc.update("INSERT INTO email_verification_code (email,failures,consumed) VALUES (?,0,TRUE) ON DUPLICATE KEY UPDATE email=email", email);
        return jdbc.queryForObject("SELECT * FROM email_verification_code WHERE email=? FOR UPDATE", (rs,n) -> {
            Timestamp expires = rs.getTimestamp("expires_at"), sent = rs.getTimestamp("sent_at");
            return new State(rs.getString("code_digest"), expires == null ? null : expires.toInstant(),
                    sent == null ? null : sent.toInstant(), rs.getInt("failures"), rs.getBoolean("consumed"));
        }, email);
    }
    public void issue(String email, String digest, Instant now) {
        jdbc.update("UPDATE email_verification_code SET code_digest=?,expires_at=?,sent_at=?,failures=0,consumed=FALSE WHERE email=?",
                digest, Timestamp.from(now.plusSeconds(600)), Timestamp.from(now), email);
    }
    public void failed(String email) {
        jdbc.update("UPDATE email_verification_code SET failures=failures+1 WHERE email=?", email);
    }
    public void consume(String email) {
        jdbc.update("UPDATE email_verification_code SET consumed=TRUE,code_digest=NULL WHERE email=?", email);
    }
}
