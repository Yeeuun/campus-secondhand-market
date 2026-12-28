package com.campusmarket.m02item.repository;

import com.campusmarket.m02item.entity.ItemImage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/** item_image 表数据访问（M02 数据所有权）。 */
@Repository
public class ItemImageRepository {

    private static final RowMapper<ItemImage> MAPPER = (rs, rowNum) -> new ItemImage(
            rs.getLong("id"),
            rs.getLong("item_id"),
            rs.getString("url"),
            rs.getInt("sort_no"),
            rs.getInt("is_cover"));

    private final JdbcTemplate jdbcTemplate;

    public ItemImageRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void batchInsert(List<ItemImage> images) {
        if (images == null || images.isEmpty()) {
            return;
        }
        List<Object[]> args = new ArrayList<>(images.size());
        for (ItemImage image : images) {
            args.add(new Object[]{image.itemId(), image.url(), image.sortNo(), image.isCover()});
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO item_image (item_id, url, sort_no, is_cover) VALUES (?, ?, ?, ?)", args);
    }

    public List<ItemImage> findByItemId(Long itemId) {
        return jdbcTemplate.query(
                "SELECT id, item_id, url, sort_no, is_cover FROM item_image WHERE item_id = ?"
                        + " ORDER BY sort_no ASC, id ASC", MAPPER, itemId);
    }

    public List<String> findUrlsByItemId(Long itemId) {
        return jdbcTemplate.queryForList(
                "SELECT url FROM item_image WHERE item_id = ? ORDER BY sort_no ASC, id ASC",
                String.class, itemId);
    }

    /** 封面地址：优先 is_cover=1，否则取排序最前的一张；无图片返回 null。 */
    public String findCoverUrl(Long itemId) {
        List<String> urls = jdbcTemplate.queryForList(
                "SELECT url FROM item_image WHERE item_id = ?"
                        + " ORDER BY is_cover DESC, sort_no ASC, id ASC LIMIT 1",
                String.class, itemId);
        return urls.isEmpty() ? null : urls.get(0);
    }

    public int deleteByItemId(Long itemId) {
        return jdbcTemplate.update("DELETE FROM item_image WHERE item_id = ?", itemId);
    }
}
