package com.campusmarket.m02item.repository;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.ItemQuery;
import com.campusmarket.m02item.entity.Item;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * item 表数据访问（M02 数据所有权）。condition 是 MySQL 关键字，SQL 中统一用反引号包裹。
 */
@Repository
public class ItemRepository {

    private static final String COLUMNS = "id, seller_id, category_id, title, price, `condition`, description,"
            + " status, audit_status, off_shelf_source, reject_reason, created_at, updated_at";

    private static final String CARD_SELECT = "SELECT it.id, it.title, it.price, it.`condition`, it.status, it.created_at,"
            + " (SELECT i.url FROM item_image i WHERE i.item_id = it.id"
            + "   ORDER BY i.is_cover DESC, i.sort_no ASC, i.id ASC LIMIT 1) AS cover_url"
            + " FROM item it";

    private static final RowMapper<Item> ITEM_MAPPER = (ResultSet rs, int rowNum) -> new Item(
            rs.getLong("id"),
            rs.getLong("seller_id"),
            rs.getLong("category_id"),
            rs.getString("title"),
            rs.getBigDecimal("price"),
            rs.getInt("condition"),
            rs.getString("description"),
            rs.getString("status"),
            rs.getString("audit_status"),
            rs.getString("off_shelf_source"),
            rs.getString("reject_reason"),
            toLocalDateTime(rs.getTimestamp("created_at")),
            toLocalDateTime(rs.getTimestamp("updated_at")));

    private static final RowMapper<ItemCardVO> CARD_MAPPER = (ResultSet rs, int rowNum) -> new ItemCardVO(
            rs.getLong("id"),
            rs.getString("title"),
            rs.getBigDecimal("price"),
            rs.getInt("condition"),
            rs.getString("cover_url"),
            rs.getString("status"),
            toLocalDateTime(rs.getTimestamp("created_at")));

    private final JdbcTemplate jdbcTemplate;

    public ItemRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(Long sellerId,
                       Long categoryId,
                       String title,
                       BigDecimal price,
                       Integer condition,
                       String description,
                       String status,
                       String auditStatus) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO item (seller_id, category_id, title, price, `condition`, description,"
                            + " status, audit_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    new String[]{"id"});
            ps.setLong(1, sellerId);
            ps.setLong(2, categoryId);
            ps.setString(3, title);
            ps.setBigDecimal(4, price);
            ps.setInt(5, condition);
            ps.setString(6, description);
            ps.setString(7, status);
            ps.setString(8, auditStatus);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增商品未返回主键");
        }
        return key.longValue();
    }

    public Item findById(Long id) {
        List<Item> list = jdbcTemplate.query("SELECT " + COLUMNS + " FROM item WHERE id = ?", ITEM_MAPPER, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<Item> findAllForAdminAudit() {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM item ORDER BY created_at DESC, id DESC", ITEM_MAPPER);
    }

    /** 加行锁，供上下架、审核与 C 模块接单复用（设计说明书写入顺序：先锁商品行）。 */
    public Item findByIdForUpdate(Long id) {
        List<Item> list = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM item WHERE id = ? FOR UPDATE", ITEM_MAPPER, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public int updateContent(Long id,
                             String title,
                             Long categoryId,
                             BigDecimal price,
                             Integer condition,
                             String description,
                             String auditStatus,
                             String rejectReason) {
        return jdbcTemplate.update(
                "UPDATE item SET title = ?, category_id = ?, price = ?, `condition` = ?, description = ?,"
                        + " audit_status = ?, reject_reason = ? WHERE id = ?",
                title, categoryId, price, condition, description, auditStatus, rejectReason, id);
    }

    public int updateStatus(Long id,
                            String status,
                            String offShelfSource,
                            String rejectReason,
                            String auditStatus) {
        return jdbcTemplate.update(
                "UPDATE item SET status = ?, off_shelf_source = ?, reject_reason = ?, audit_status = ?"
                        + " WHERE id = ?",
                status, offShelfSource, rejectReason, auditStatus, id);
    }

    public int updateStatusOnly(Long id, String status) {
        return jdbcTemplate.update("UPDATE item SET status = ? WHERE id = ?", status, id);
    }

    public int updateAuditStatus(Long id, String auditStatus) {
        return jdbcTemplate.update("UPDATE item SET audit_status = ? WHERE id = ?", auditStatus, id);
    }

    public long count(ItemQuery query) {
        return count(query, Collections.emptyList());
    }

    /**
     * 统计条数。excludedSellerIds 用于 M13 可见性：存在任一方向拉黑关系的卖家整批排除，
     * 条件必须下推到 SQL，否则分页与 total 会与列表不一致。
     */
    public long count(ItemQuery query, Collection<Long> excludedSellerIds) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT COUNT(*) FROM item it" + whereClause(query, args, excludedSellerIds);
        Long total = jdbcTemplate.queryForObject(sql, Long.class, args.toArray());
        return total == null ? 0L : total;
    }

    public List<ItemCardVO> findCards(ItemQuery query, int offset, int pageSize) {
        return findCards(query, offset, pageSize, Collections.emptyList());
    }

    public List<ItemCardVO> findCards(ItemQuery query,
                                      int offset,
                                      int pageSize,
                                      Collection<Long> excludedSellerIds) {
        List<Object> args = new ArrayList<>();
        String sql = CARD_SELECT + whereClause(query, args, excludedSellerIds)
                + " ORDER BY it.created_at DESC, it.id DESC LIMIT ? OFFSET ?";
        args.add(pageSize);
        args.add(offset);
        return jdbcTemplate.query(sql, CARD_MAPPER, args.toArray());
    }

    /** 供 M03 组装收藏列表：批量取卡片，避免逐条查询。 */
    public Map<Long, ItemCardVO> findCardsByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        String placeholders = String.join(", ", Collections.nCopies(ids.size(), "?"));
        List<ItemCardVO> cards = jdbcTemplate.query(
                CARD_SELECT + " WHERE it.id IN (" + placeholders + ")", CARD_MAPPER, ids.toArray());
        return cards.stream().collect(Collectors.toMap(ItemCardVO::id, Function.identity(), (a, b) -> a));
    }

    /**
     * M11 相关推荐候选：同分类在售商品，优先成色相同，其次按发布时间倒序。
     * 带出卖家 ID 供服务层按 M13 拉黑关系过滤；自身与排除商品不在候选内。
     */
    public record RelatedCandidate(Long sellerId, ItemCardVO card) {
    }

    private static final String RELATED_SELECT = "SELECT it.seller_id, it.id, it.title, it.price, it.`condition`, it.status,"
            + " it.created_at,"
            + " (SELECT i.url FROM item_image i WHERE i.item_id = it.id"
            + "   ORDER BY i.is_cover DESC, i.sort_no ASC, i.id ASC LIMIT 1) AS cover_url"
            + " FROM item it";

    private static final RowMapper<RelatedCandidate> RELATED_MAPPER = (ResultSet rs, int rowNum) -> new RelatedCandidate(
            rs.getLong("seller_id"),
            new ItemCardVO(
                    rs.getLong("id"),
                    rs.getString("title"),
                    rs.getBigDecimal("price"),
                    rs.getInt("condition"),
                    rs.getString("cover_url"),
                    rs.getString("status"),
                    toLocalDateTime(rs.getTimestamp("created_at"))));

    public List<RelatedCandidate> findRelatedCandidates(Long categoryId,
                                                        Long excludeItemId,
                                                        Integer condition,
                                                        int limit) {
        int preferredCondition = condition == null ? -1 : condition;
        return jdbcTemplate.query(
                RELATED_SELECT
                        + " WHERE it.status = 'on_sale' AND it.category_id = ? AND it.id <> ?"
                        + " ORDER BY CASE WHEN it.`condition` = ? THEN 0 ELSE 1 END, it.created_at DESC, it.id DESC"
                        + " LIMIT ?",
                RELATED_MAPPER,
                categoryId, excludeItemId, preferredCondition, limit);
    }

    public boolean existsById(Long id) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM item WHERE id = ?", Long.class, id);
        return count != null && count > 0;
    }

    /** 求购撮合 / 个性化推荐候选：在售商品按最新发布优先截断，封面取首图。 */
    public List<MatchCandidate> findOnSaleMatchCandidates(int limit) {
        return jdbcTemplate.query(
                "SELECT it.id, it.seller_id, it.category_id, it.title, it.description, it.price,"
                        + " it.`condition`, it.created_at,"
                        + " (SELECT ii.url FROM item_image ii WHERE ii.item_id = it.id"
                        + "   ORDER BY ii.is_cover DESC, ii.sort_no ASC, ii.id ASC LIMIT 1) AS cover_url"
                        + " FROM item it WHERE it.status = 'on_sale'"
                        + " ORDER BY it.created_at DESC, it.id DESC LIMIT ?",
                (rs, rowNum) -> new MatchCandidate(
                        rs.getLong("id"),
                        rs.getLong("seller_id"),
                        rs.getLong("category_id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getBigDecimal("price"),
                        rs.getObject("condition") == null ? null : rs.getInt("condition"),
                        toLocalDateTime(rs.getTimestamp("created_at")),
                        rs.getString("cover_url")),
                limit);
    }

    /** 按 ID 批量读取商品，供推荐服务分析近期浏览/收藏偏好；不存在的 ID 自动忽略。 */
    public List<MatchCandidate> findMatchCandidatesByIds(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Long> clean = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) {
            return List.of();
        }
        String marks = String.join(",", java.util.Collections.nCopies(clean.size(), "?"));
        return jdbcTemplate.query(
                "SELECT it.id, it.seller_id, it.category_id, it.title, it.description, it.price,"
                        + " it.`condition`, it.created_at,"
                        + " (SELECT ii.url FROM item_image ii WHERE ii.item_id = it.id"
                        + "   ORDER BY ii.is_cover DESC, ii.sort_no ASC, ii.id ASC LIMIT 1) AS cover_url"
                        + " FROM item it WHERE it.id IN (" + marks + ")",
                (rs, rowNum) -> new MatchCandidate(
                        rs.getLong("id"),
                        rs.getLong("seller_id"),
                        rs.getLong("category_id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getBigDecimal("price"),
                        rs.getObject("condition") == null ? null : rs.getInt("condition"),
                        toLocalDateTime(rs.getTimestamp("created_at")),
                        rs.getString("cover_url")),
                clean.toArray());
    }

    /** 同分类已售商品价格均值；condition 非空时先查同成色，供 M12 校内行情参考估价。 */
    public PriceStats findSoldPriceStats(Long categoryId, Integer condition) {
        if (categoryId == null) {
            return new PriceStats(0L, null);
        }
        String sql = "SELECT COUNT(*) AS cnt, AVG(price) AS avg_price FROM item"
                + " WHERE status = 'sold' AND category_id = ?"
                + (condition == null ? "" : " AND `condition` = ?");
        Object[] args = condition == null
                ? new Object[]{categoryId}
                : new Object[]{categoryId, condition};
        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> {
            long count = rs.getLong("cnt");
            return new PriceStats(count, count > 0 ? rs.getBigDecimal("avg_price") : null);
        }, args);
    }

    public record MatchCandidate(
            Long id,
            Long sellerId,
            Long categoryId,
            String title,
            String description,
            BigDecimal price,
            Integer condition,
            LocalDateTime createdAt,
            String coverUrl) {
    }

    public record PriceStats(long count, BigDecimal averagePrice) {
    }

    public List<Long> findOnSaleIdsBySeller(Long sellerId) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM item WHERE seller_id = ? AND status = 'on_sale' ORDER BY id ASC",
                Long.class, sellerId);
    }

    private String whereClause(ItemQuery query, List<Object> args) {
        return whereClause(query, args, Collections.emptyList());
    }

    private String whereClause(ItemQuery query, List<Object> args, Collection<Long> excludedSellerIds) {
        StringBuilder sql = new StringBuilder(" WHERE 1 = 1");
        if (StringUtils.hasText(query.getStatus())) {
            sql.append(" AND it.status = ?");
            args.add(query.getStatus());
        }
        if (query.getSellerId() != null) {
            sql.append(" AND it.seller_id = ?");
            args.add(query.getSellerId());
        }
        if (query.getCategoryId() != null) {
            sql.append(" AND it.category_id = ?");
            args.add(query.getCategoryId());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            sql.append(" AND (it.title LIKE ? OR it.description LIKE ?)");
            String like = "%" + query.getKeyword() + "%";
            args.add(like);
            args.add(like);
        }
        if (query.getMinPrice() != null) {
            sql.append(" AND it.price >= ?");
            args.add(query.getMinPrice());
        }
        if (query.getMaxPrice() != null) {
            sql.append(" AND it.price <= ?");
            args.add(query.getMaxPrice());
        }
        if (query.getConditions() != null && !query.getConditions().isEmpty()) {
            sql.append(" AND it.`condition` IN (")
                    .append(String.join(", ", Collections.nCopies(query.getConditions().size(), "?")))
                    .append(")");
            args.addAll(query.getConditions());
        }
        if (excludedSellerIds != null && !excludedSellerIds.isEmpty()) {
            List<Long> sellers = excludedSellerIds.stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(id -> id > 0)
                    .distinct()
                    .toList();
            if (!sellers.isEmpty()) {
                sql.append(" AND it.seller_id NOT IN (")
                        .append(String.join(", ", Collections.nCopies(sellers.size(), "?")))
                        .append(")");
                args.addAll(sellers);
            }
        }
        return sql.toString();
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
