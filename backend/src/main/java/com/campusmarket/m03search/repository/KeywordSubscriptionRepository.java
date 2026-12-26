package com.campusmarket.m03search.repository;

import com.campusmarket.m03search.entity.KeywordSubscription;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/** keyword_subscription 表数据访问（M03 数据所有权），不直接读取其他模块的表。 */
@Repository
public class KeywordSubscriptionRepository {

    private static final String COLUMNS = "id, user_id, keyword, category_id, max_price, enabled, created_at, updated_at";

    private static final RowMapper<KeywordSubscription> MAPPER = (rs, rowNum) -> {
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        return new KeywordSubscription(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getString("keyword"),
                rs.getObject("category_id") == null ? null : rs.getLong("category_id"),
                rs.getBigDecimal("max_price"),
                rs.getBoolean("enabled"),
                createdAt == null ? null : createdAt.toLocalDateTime(),
                updatedAt == null ? null : updatedAt.toLocalDateTime());
    };

    private final JdbcTemplate jdbcTemplate;

    public KeywordSubscriptionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<KeywordSubscription> findByUserId(Long userId) {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM keyword_subscription WHERE user_id = ?"
                        + " ORDER BY created_at DESC, id DESC",
                MAPPER, userId);
    }

    public KeywordSubscription findById(Long id) {
        List<KeywordSubscription> rows = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM keyword_subscription WHERE id = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public long countByUser(Long userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM keyword_subscription WHERE user_id = ?", Long.class, userId);
        return count == null ? 0L : count;
    }

    public long insert(Long userId, String keyword, Long categoryId, BigDecimal maxPrice, boolean enabled) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO keyword_subscription (user_id, keyword, category_id, max_price, enabled)"
                            + " VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, userId);
            ps.setString(2, keyword);
            if (categoryId == null) {
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(3, categoryId);
            }
            if (maxPrice == null) {
                ps.setNull(4, java.sql.Types.DECIMAL);
            } else {
                ps.setBigDecimal(4, maxPrice);
            }
            ps.setBoolean(5, enabled);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增关键词订阅未返回主键");
        }
        return key.longValue();
    }

    public int update(Long id, Long userId, String keyword, Long categoryId, BigDecimal maxPrice, boolean enabled) {
        return jdbcTemplate.update(
                "UPDATE keyword_subscription SET keyword = ?, category_id = ?, max_price = ?, enabled = ?,"
                        + " updated_at = CURRENT_TIMESTAMP(6) WHERE id = ? AND user_id = ?",
                keyword, categoryId, maxPrice, enabled, id, userId);
    }

    public int delete(Long id, Long userId) {
        return jdbcTemplate.update(
                "DELETE FROM keyword_subscription WHERE id = ? AND user_id = ?", id, userId);
    }

    /**
     * 取出启用中的订阅候选，分类与价格条件在 SQL 内先做粗过滤；
     * 关键词与语义扩展匹配交由 Service 在内存中完成，便于统一处理全半角、大小写与同义词。
     */
    public List<KeywordSubscription> findEnabledCandidates(Long categoryId, BigDecimal price) {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM keyword_subscription"
                        + " WHERE enabled = 1"
                        + " AND (category_id IS NULL OR category_id = ?)"
                        + " AND (max_price IS NULL OR max_price >= ?)"
                        + " ORDER BY user_id ASC, id ASC",
                MAPPER, categoryId, price);
    }
}