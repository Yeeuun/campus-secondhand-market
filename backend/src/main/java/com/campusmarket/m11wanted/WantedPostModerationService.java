package com.campusmarket.m11wanted;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class WantedPostModerationService {
    public record Post(long id, String title, String description, String status) {}

    private final JdbcTemplate jdbc;

    public WantedPostModerationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Post> find(long id) {
        return jdbc.query("SELECT id, title, description, status FROM wanted_post WHERE id = ?",
                (rs, row) -> new Post(rs.getLong("id"), rs.getString("title"),
                        rs.getString("description"), rs.getString("status")), id).stream().findFirst();
    }

    /** The caller joins this update to its audit transaction. */
    public boolean forceClose(long id) {
        return jdbc.update("""
                UPDATE wanted_post SET status = 'off_shelf', updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status IN ('open', 'closed')
                """, id) == 1;
    }
}
