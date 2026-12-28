package com.campusmarket.m11wanted;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/** wanted_post 表数据访问（V014），不直接读取其他模块的表。 */
@Repository
public class WantedPostRepository {

    private static final String COLUMNS =
            "id, buyer_id, category_id, condition_expectation, title, max_price, description, status,"
                    + " created_at, updated_at";

    private static final RowMapper<WantedPost> MAPPER = (ResultSet rs, int rowNum) -> new WantedPost(
            rs.getLong("id"),
            rs.getLong("buyer_id"),
            rs.getLong("category_id"),
            rs.getObject("condition_expectation") == null ? null : rs.getInt("condition_expectation"),
            rs.getString("title"),
            rs.getBigDecimal("max_price"),
            rs.getString("description"),
            rs.getString("status"),
            toLocalDateTime(rs.getTimestamp("created_at")),
            toLocalDateTime(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbcTemplate;

    public WantedPostRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(Long buyerId, Long categoryId, Integer conditionExpectation,
                       String title, BigDecimal maxPrice, String description) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO wanted_post (buyer_id, category_id, condition_expectation, title, max_price,"
                            + " description, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    new String[]{"id"});
            ps.setLong(1, buyerId);
            ps.setLong(2, categoryId);
            if (conditionExpectation == null) {
                ps.setNull(3, java.sql.Types.TINYINT);
            } else {
                ps.setInt(3, conditionExpectation);
            }
            ps.setString(4, title);
            ps.setBigDecimal(5, maxPrice);
            ps.setString(6, description);
            ps.setString(7, WantedPost.STATUS_OPEN);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增求购帖未返回主键");
        }
        return key.longValue();
    }

    /** 兼容旧调用：未填写成色期望。 */
    public long insert(Long buyerId, Long categoryId, String title, BigDecimal maxPrice, String description) {
        return insert(buyerId, categoryId, null, title, maxPrice, description);
    }

    public WantedPost findById(Long id) {
        List<WantedPost> rows = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM wanted_post WHERE id = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 行锁读取，供编辑、关闭、重开与管理员处置并发互斥。 */
    public WantedPost findByIdForUpdate(Long id) {
        List<WantedPost> rows = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM wanted_post WHERE id = ? FOR UPDATE", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 求购广场仅展示 open 帖子，closed 由用户自行关闭，off_shelf 为管理员处置不可见。 */
    public List<WantedPost> listOpen() {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM wanted_post WHERE status = ?"
                        + " ORDER BY created_at DESC, id DESC",
                MAPPER, WantedPost.STATUS_OPEN);
    }

    /** 求购广场分页（SRS 6.2 分页浏览）：同一排序口径，只取当页数据。 */
    public List<WantedPost> listOpen(int limit, int offset) {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM wanted_post WHERE status = ?"
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                MAPPER, WantedPost.STATUS_OPEN, limit, offset);
    }

    /** 求购广场 open 帖子总数，供分页返回 total。 */
    public long countOpen() {
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM wanted_post WHERE status = ?",
                Long.class, WantedPost.STATUS_OPEN);
        return total == null ? 0L : total;
    }

    public List<WantedPost> listByBuyer(Long buyerId) {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM wanted_post WHERE buyer_id = ?"
                        + " ORDER BY created_at DESC, id DESC",
                MAPPER, buyerId);
    }

    /** 仅本人且非管理员下架状态的帖子允许编辑。 */
    public int updateContent(Long id, Long buyerId, Long categoryId, Integer conditionExpectation,
                             String title, BigDecimal maxPrice, String description) {
        return jdbcTemplate.update(
                "UPDATE wanted_post SET category_id = ?, condition_expectation = ?, title = ?, max_price = ?,"
                        + " description = ?, updated_at = CURRENT_TIMESTAMP(6)"
                        + " WHERE id = ? AND buyer_id = ? AND status IN (?, ?)",
                categoryId, conditionExpectation, title, maxPrice, description, id, buyerId,
                WantedPost.STATUS_OPEN, WantedPost.STATUS_CLOSED);
    }

    /** 兼容旧调用：未填写成色期望。 */
    public int updateContent(Long id, Long buyerId, Long categoryId, String title,
                             BigDecimal maxPrice, String description) {
        return updateContent(id, buyerId, categoryId, null, title, maxPrice, description);
    }

    public int closeByOwner(Long id, Long buyerId) {
        return jdbcTemplate.update(
                "UPDATE wanted_post SET status = ?, updated_at = CURRENT_TIMESTAMP(6)"
                        + " WHERE id = ? AND buyer_id = ? AND status = ?",
                WantedPost.STATUS_CLOSED, id, buyerId, WantedPost.STATUS_OPEN);
    }

    /** 只允许 closed → open；管理员处置后的 off_shelf 永远不满足条件。 */
    public int reopenByOwner(Long id, Long buyerId) {
        return jdbcTemplate.update(
                "UPDATE wanted_post SET status = ?, updated_at = CURRENT_TIMESTAMP(6)"
                        + " WHERE id = ? AND buyer_id = ? AND status = ?",
                WantedPost.STATUS_OPEN, id, buyerId, WantedPost.STATUS_CLOSED);
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}