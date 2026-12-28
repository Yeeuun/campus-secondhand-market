package com.campusmarket.m06review.repository;

import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m06review.entity.Review;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class JdbcReviewRepository {
    public record ModerationReview(long id, long orderId, String level, String content, boolean hidden) {}
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public JdbcReviewRepository(JdbcTemplate jdbc,ObjectMapper json) { this.jdbc=jdbc;this.json=json; }
    private final TypeReference<List<String>> stringList = new TypeReference<>() {};
    private List<String> decode(String text) {
        try {
            // MySQL JSON and H2 TEXT both map to a JSON array string.
            return json.readValue(text,stringList);
        } catch(Exception e) { throw new IllegalStateException("Stored review image JSON is invalid",e); }
    }
    private String encode(List<String> urls) { try { return json.writeValueAsString(urls); } catch(Exception e) { throw new IllegalStateException(e); } }
    private RowMapper<Review> mapper() { return (r,n)-> new Review(r.getLong("id"),r.getLong("order_id"),r.getLong("item_id"),r.getLong("from_user_id"),r.getLong("to_user_id"),r.getString("level"),r.getString("content"),decode(r.getString("images")),r.getBoolean("is_auto_good"),r.getTimestamp("created_at").toLocalDateTime()); }
    public Review find(long order,long author) {
        return jdbc.query("SELECT * FROM review WHERE order_id=? AND from_user_id=?",mapper(),order,author).stream().findFirst().orElse(null);
    }
    public Review findById(long id) {
        return jdbc.query("SELECT * FROM review WHERE id=?",mapper(),id).stream().findFirst().orElse(null);
    }
    public boolean isHidden(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT is_hidden FROM review WHERE id=?", Boolean.class, id));
    }
    public List<Review> history(long after,int limit) {
        return jdbc.query("SELECT * FROM review WHERE id>? AND is_hidden=FALSE ORDER BY id LIMIT ?",mapper(),after,limit);
    }
    public Page<ModerationReview> listForModeration(String status, String keyword, int size, int offset) {
        String where = " WHERE (? = 'all' OR is_hidden = ?) AND content LIKE ?";
        boolean hidden = "hidden".equals(status);
        String pattern = "%" + keyword + "%";
        var rows = jdbc.query("SELECT id,order_id,level,content,is_hidden FROM review" + where
                        + " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                (rs, n) -> new ModerationReview(rs.getLong("id"), rs.getLong("order_id"),
                        rs.getString("level"), rs.getString("content"), rs.getBoolean("is_hidden")),
                status, hidden, pattern, size, offset);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM review" + where, Long.class,
                status, hidden, pattern);
        return new Page<>(rows, total);
    }
    public boolean hide(long id,LocalDateTime now) {
        return jdbc.update("UPDATE review SET is_hidden=TRUE,updated_at=? WHERE id=? AND is_hidden=FALSE",now,id)==1;
    }
    public Review insert(long orderId,long itemId,long author,long recipient,String level,String content,List<String> images,boolean auto,LocalDateTime now) {
        jdbc.update("INSERT INTO review(order_id,item_id,from_user_id,to_user_id,level,content,images,is_auto_good,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)",orderId,itemId,author,recipient,level,content,encode(images),auto,now,now);
        return find(orderId,author);
    }
    public Page<Review> list(Long itemId,Long userId,int size,int offset) {
        long id=itemId!=null?itemId:userId;
        String where=(itemId!=null?"item_id=?":"to_user_id=?")+" AND is_hidden=FALSE";
        return new Page<>(jdbc.query("SELECT * FROM review WHERE "+where+" ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",mapper(),id,size,offset),jdbc.queryForObject("SELECT COUNT(*) FROM review WHERE "+where,Long.class,id));
    }
}
