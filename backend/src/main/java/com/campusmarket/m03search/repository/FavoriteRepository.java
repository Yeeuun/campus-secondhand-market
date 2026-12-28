package com.campusmarket.m03search.repository;

import com.campusmarket.m03search.entity.Favorite;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;

/** favorite 表数据访问（M03 数据所有权），不访问 M02 的商品表。 */
@Repository
public class FavoriteRepository {

    private static final RowMapper<Favorite> MAPPER = (rs, rowNum) -> {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new Favorite(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getLong("item_id"),
                createdAt == null ? null : createdAt.toLocalDateTime());
    };

    private final JdbcTemplate jdbcTemplate;

    public FavoriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 依赖 uk_user_item 唯一键，重复收藏保持不变。 */
    public int insertIgnore(Long userId, Long itemId) {
        return jdbcTemplate.update(
                "INSERT IGNORE INTO favorite (user_id, item_id) VALUES (?, ?)", userId, itemId);
    }

    public int delete(Long userId, Long itemId) {
        return jdbcTemplate.update(
                "DELETE FROM favorite WHERE user_id = ? AND item_id = ?", userId, itemId);
    }

    public boolean exists(Long userId, Long itemId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM favorite WHERE user_id = ? AND item_id = ?",
                Long.class, userId, itemId);
        return count != null && count > 0;
    }

    public long countByUser(Long userId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM favorite WHERE user_id = ?", Long.class, userId);
        return count == null ? 0L : count;
    }

    /** 最近收藏的商品 ID（新的在前），供猜你喜欢分析分类/关键词偏好。 */
    public List<Long> findItemIdsByUser(Long userId, int limit) {
        return jdbcTemplate.queryForList(
                "SELECT item_id FROM favorite WHERE user_id = ?"
                        + " ORDER BY created_at DESC, id DESC LIMIT ?",
                Long.class, userId, limit);
    }

    /** 全站收藏热度最高的商品 ID，供首页“热门”回退使用。 */
    public List<Long> findPopularItemIds(int limit) {
        return jdbcTemplate.queryForList(
                "SELECT item_id FROM favorite GROUP BY item_id"
                        + " ORDER BY COUNT(*) DESC, MAX(created_at) DESC LIMIT ?",
                Long.class, limit);
    }

    public List<Favorite> findPage(Long userId, int offset, int pageSize) {
        return jdbcTemplate.query(
                "SELECT id, user_id, item_id, created_at FROM favorite WHERE user_id = ?"
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                MAPPER, userId, pageSize, offset);
    }
}
