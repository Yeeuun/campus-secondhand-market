package com.campusmarket.m01auth.repository;

import com.campusmarket.m01auth.entity.Account;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    private final JdbcTemplate jdbc;
    private static final RowMapper<Account> MAPPER = (rs, n) -> new Account(rs.getLong("id"),
            rs.getString("email"), rs.getString("nickname"), rs.getString("avatar_url"),
            rs.getString("role"), rs.getString("status"), rs.getTimestamp("registered_at").toInstant(), rs.getString("bio"));
    public AccountRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public Optional<Account> find(long id) {
        return jdbc.query("SELECT * FROM `user` WHERE id=?", MAPPER, id).stream().findFirst();
    }
    public List<Account> findAllForAdmin() {
        return jdbc.query("SELECT * FROM `user` ORDER BY id DESC", MAPPER);
    }
    public Optional<Account> lockByEmail(String email) {
        return jdbc.query("SELECT * FROM `user` WHERE email=? FOR UPDATE", MAPPER, email).stream().findFirst();
    }
    public Optional<Account> lock(long id) {
        return jdbc.query("SELECT * FROM `user` WHERE id=? FOR UPDATE", MAPPER, id).stream().findFirst();
    }
    public Account create(String email, Instant now) {
        jdbc.update("INSERT INTO `user` (email,nickname,role,status,registered_at,updated_at) VALUES (?,?,'user','active',?,?)",
                email, email.substring(0, email.indexOf('@')), Timestamp.from(now), Timestamp.from(now));
        return lockByEmail(email).orElseThrow();
    }
    public void updateProfile(long id, String nickname, String avatar, String bio, Instant now) {
        jdbc.update("UPDATE `user` SET nickname=?,avatar_url=?,bio=?,updated_at=? WHERE id=?", nickname, avatar, bio, Timestamp.from(now), id);
    }
    public boolean updateStatus(long id, String status, Instant now) {
        return jdbc.update("UPDATE `user` SET status=?,updated_at=? WHERE id=?", status, Timestamp.from(now), id) == 1;
    }
}
