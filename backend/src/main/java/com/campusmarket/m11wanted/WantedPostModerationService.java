package com.campusmarket.m11wanted;

import java.util.Optional;
import com.campusmarket.integration.abcd.support.Page;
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

    public Page<Post> listForModeration(String status, String keyword, int size, int offset) {
        String where = " WHERE (? = 'all' OR status = ?) AND (title LIKE ? OR description LIKE ?)";
        String pattern = "%" + keyword + "%";
        var mapper = (org.springframework.jdbc.core.RowMapper<Post>) (rs, row) -> new Post(rs.getLong("id"),
                rs.getString("title"), rs.getString("description"), rs.getString("status"));
        var rows = jdbc.query("SELECT id,title,description,status FROM wanted_post" + where
                        + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                mapper, status, status, pattern, pattern, size, offset);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM wanted_post" + where, Long.class,
                status, status, pattern, pattern);
        return new Page<>(rows, total);
    }

    /** The caller joins this update to its audit transaction. */
    public boolean forceClose(long id) {
        return jdbc.update("""
                UPDATE wanted_post SET status = 'off_shelf', updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status IN ('open', 'closed')
                """, id) == 1;
    }
}
