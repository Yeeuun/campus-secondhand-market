package com.campusmarket.m13block.repository;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BlockRepository {
    private final JdbcTemplate jdbc;
    public BlockRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public boolean outgoing(long actor, long target) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_block WHERE blocker_id=? AND blocked_id=?", Integer.class, actor, target) > 0;
    }
    public boolean either(long a, long b) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_block WHERE (blocker_id=? AND blocked_id=?) OR (blocker_id=? AND blocked_id=?)", Integer.class, a,b,b,a) > 0;
    }
    public void add(long actor, long target) {
        jdbc.update("INSERT INTO user_block(blocker_id,blocked_id) VALUES(?,?)", actor,target);
    }
    public void remove(long actor, long target) {
        jdbc.update("DELETE FROM user_block WHERE blocker_id=? AND blocked_id=?", actor,target);
    }
    public List<BlockedUser> list(long actor) {
        return jdbc.query("SELECT u.id,u.nickname,u.avatar_url,b.created_at FROM user_block b JOIN `user` u ON u.id=b.blocked_id WHERE b.blocker_id=? ORDER BY b.created_at DESC,b.blocked_id DESC",
                (rs,n)->new BlockedUser(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant()),actor);
    }
    public record BlockedUser(long id,String nickname,String avatarUrl,java.time.Instant blockedAt) {}
    public Set<Long> related(long actor, Collection<Long> targets, boolean eitherDirection) {
        if(targets==null || targets.isEmpty()) return Set.of();
        List<Long> ids=targets.stream().filter(Objects::nonNull).filter(id->id>0).distinct().toList();
        if(ids.isEmpty()) return Set.of();
        String marks=String.join(",",Collections.nCopies(ids.size(),"?"));
        List<Object> args=new ArrayList<>(); args.add(actor); args.addAll(ids);
        String sql="SELECT blocked_id FROM user_block WHERE blocker_id=? AND blocked_id IN ("+marks+")";
        if(eitherDirection) { sql+=" UNION SELECT blocker_id FROM user_block WHERE blocked_id=? AND blocker_id IN ("+marks+")"; args.add(actor); args.addAll(ids); }
        return Set.copyOf(jdbc.queryForList(sql,Long.class,args.toArray()));
    }
    /** 与 actor 存在任一方向拉黑关系的全部用户 ID，供列表/检索一次性排除，避免逐条判断。 */
    public Set<Long> allRelated(long actor) {
        return Set.copyOf(jdbc.queryForList(
                "SELECT blocked_id FROM user_block WHERE blocker_id=? UNION SELECT blocker_id FROM user_block WHERE blocked_id=?",
                Long.class, actor, actor));
    }
}
