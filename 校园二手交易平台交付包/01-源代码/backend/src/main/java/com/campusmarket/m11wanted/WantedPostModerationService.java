package com.campusmarket.m11wanted;

import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import com.campusmarket.integration.abcd.support.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 求购帖的治理侧只读查询与强制下架能力，供 M08 管理端组装人工审核页面。
 *
 * <p>V2.9 明确求购本轮不接入 M10 AI 预审，仅做本地敏感词硬拦截 + 管理员人工审核，
 * 因此管理端需要能按状态分页浏览求购帖；本类只提供数据能力，不暴露 /api/v1/admin 路径。</p>
 */
@Service
public class WantedPostModerationService {
    public record Post(long id, String title, String description, String status) {}

    /** 管理端列表行：带发布人、分类、预算与发布时间，便于人工判断是否违规。 */
    public record AdminWantedPostRow(long id, long buyerId, Long categoryId, String title, String description,
                                     BigDecimal maxPrice, String status, LocalDateTime createdAt) {}

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> STATUSES = Set.of("open", "closed", "off_shelf");
    private static final String COLUMNS =
            "id, buyer_id, category_id, title, description, max_price, status, created_at";

    private final JdbcTemplate jdbc;

    public WantedPostModerationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Post> find(long id) {
        return jdbc.query("SELECT id, title, description, status FROM wanted_post WHERE id = ?",
                (rs, row) -> new Post(rs.getLong("id"), rs.getString("title"),
                        rs.getString("description"), rs.getString("status")), id).stream().findFirst();
    }

    /**
     * 管理端分页浏览求购帖（人工审核用）：status 为空表示全部，可选 open/closed/off_shelf；
     * 页码从 1 开始，页大小默认 20、上限 50，倒序按最新发布优先。
     */
    public PageResult<AdminWantedPostRow> list(String status, int page, int size) {
        String normalized = normalizeStatus(status);
        int safePage = Math.max(page, 1);
        int safeSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        int offset = Math.toIntExact(Math.min((long) (safePage - 1) * safeSize, Integer.MAX_VALUE));
        long total = count(normalized);
        List<AdminWantedPostRow> rows = normalized == null
                ? jdbc.query("SELECT " + COLUMNS + " FROM wanted_post ORDER BY id DESC LIMIT ? OFFSET ?",
                        this::mapRow, safeSize, offset)
                : jdbc.query("SELECT " + COLUMNS + " FROM wanted_post WHERE status = ?"
                        + " ORDER BY id DESC LIMIT ? OFFSET ?", this::mapRow, normalized, safeSize, offset);
        return PageResult.of(rows, total, safePage, safeSize);
    }

    /** 与 {@link #list} 同口径的总数，便于管理端只取数量。 */
    public long count(String status) {
        String normalized = normalizeStatus(status);
        Long total = normalized == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM wanted_post", Long.class)
                : jdbc.queryForObject("SELECT COUNT(*) FROM wanted_post WHERE status = ?",
                        Long.class, normalized);
        return total == null ? 0L : total;
    }

    /**
     * M08 管理端内容巡查入口：按状态 + 关键词（标题/描述）模糊检索，固定 offset 分页。
     * status 传 "all" 表示全部；与 {@link #list} 并存，供管理端不同页面使用。
     */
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

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toLowerCase(java.util.Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购状态仅支持 open / closed / off_shelf");
        }
        return normalized;
    }

    private AdminWantedPostRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        long categoryId = rs.getLong("category_id");
        Long category = rs.wasNull() ? null : categoryId;
        java.sql.Timestamp createdAt = rs.getTimestamp("created_at");
        return new AdminWantedPostRow(rs.getLong("id"), rs.getLong("buyer_id"), category,
                rs.getString("title"), rs.getString("description"), rs.getBigDecimal("max_price"),
                rs.getString("status"), createdAt == null ? null : createdAt.toLocalDateTime());
    }
}