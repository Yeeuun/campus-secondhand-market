package com.campusmarket.m08admin.repository;

import com.campusmarket.m08admin.entity.Category;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class CategoryRepository {
    private static final String SELECT_COLUMNS = "id, parent_id, name, level, sort_order, enabled, created_at, updated_at";
    private final JdbcTemplate jdbcTemplate;

    public CategoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Category> findAll() {
        return jdbcTemplate.query("SELECT " + SELECT_COLUMNS + " FROM category ORDER BY level, sort_order, id",
                (rs, rowNum) -> new Category(
                        rs.getLong("id"),
                        rs.getObject("parent_id", Long.class),
                        rs.getString("name"),
                        rs.getInt("level"),
                        rs.getInt("sort_order"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("updated_at").toLocalDateTime()));
    }

    /** 用户端公开分类：只返回启用中的分类，按层级与排序号输出。 */
    public List<Category> findEnabled() {
        return jdbcTemplate.query("SELECT " + SELECT_COLUMNS + " FROM category WHERE enabled = 1 "
                        + "ORDER BY level, sort_order, id",
                (rs, rowNum) -> new Category(
                        rs.getLong("id"),
                        rs.getObject("parent_id", Long.class),
                        rs.getString("name"),
                        rs.getInt("level"),
                        rs.getInt("sort_order"),
                        rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("updated_at").toLocalDateTime()));
    }

    public Optional<Category> findById(long id) {
        return findById(id, false);
    }

    public Optional<Category> findByIdForUpdate(long id) {
        return findById(id, true);
    }

    private Optional<Category> findById(long id, boolean lock) {
        List<Category> rows = jdbcTemplate.query("SELECT " + SELECT_COLUMNS + " FROM category WHERE id = ?"
                        + (lock ? " FOR UPDATE" : ""),
                (rs, rowNum) -> new Category(
                        rs.getLong("id"), rs.getObject("parent_id", Long.class), rs.getString("name"),
                        rs.getInt("level"), rs.getInt("sort_order"), rs.getBoolean("enabled"),
                        rs.getTimestamp("created_at").toLocalDateTime(), rs.getTimestamp("updated_at").toLocalDateTime()),
                id);
        return rows.stream().findFirst();
    }

    public long insert(Long parentId, String name, int level, int sortOrder, boolean enabled) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO category (parent_id, name, level, sort_order, enabled) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setObject(1, parentId);
            statement.setString(2, name);
            statement.setInt(3, level);
            statement.setInt(4, sortOrder);
            statement.setBoolean(5, enabled);
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void update(long id, Long parentId, String name, int level, int sortOrder, boolean enabled) {
        jdbcTemplate.update(
                "UPDATE category SET parent_id = ?, name = ?, level = ?, sort_order = ?, enabled = ? WHERE id = ?",
                parentId, name, level, sortOrder, enabled, id);
    }

    public void updateEnabled(long id, boolean enabled) {
        jdbcTemplate.update("UPDATE category SET enabled = ? WHERE id = ?", enabled, id);
    }

    public boolean hasChildren(long id) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM category WHERE parent_id = ?", Integer.class, id);
        return count != null && count > 0;
    }

    public boolean hasEnabledChildren(long id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE parent_id = ? AND enabled = TRUE", Integer.class, id);
        return count != null && count > 0;
    }

    public boolean existsSiblingName(Long parentId, String name, Long excludingId) {
        String sql = "SELECT COUNT(*) FROM category WHERE "
                + (parentId == null ? "parent_id IS NULL" : "parent_id = ?")
                + " AND LOWER(name) = LOWER(?)"
                + (excludingId == null ? "" : " AND id <> ?");
        Object[] args;
        if (parentId == null) {
            args = excludingId == null ? new Object[]{name} : new Object[]{name, excludingId};
        } else {
            args = excludingId == null ? new Object[]{parentId, name} : new Object[]{parentId, name, excludingId};
        }
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return count != null && count > 0;
    }
}
