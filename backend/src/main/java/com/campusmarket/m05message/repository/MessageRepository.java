package com.campusmarket.m05message.repository;

import com.campusmarket.m05message.entity.Conversation;
import com.campusmarket.m05message.dto.MessageViews.Message;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.*;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {
    private final JdbcTemplate jdbc;
    public MessageRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private static final RowMapper<Conversation> THREAD=(r,n)->new Conversation(r.getLong("id"),r.getLong("item_id"),
            r.getLong("buyer_id"),r.getLong("seller_id"),r.getString("item_title"),r.getLong("buyer_read_id"),r.getLong("seller_read_id"),r.getTimestamp("last_message_at").toInstant());
    private static final RowMapper<Message> MESSAGE=(r,n)->new Message(r.getLong("id"),r.getLong("sender_id"),r.getString("content"),r.getTimestamp("created_at").toInstant());
    public Conversation find(long id) { return jdbc.query("SELECT * FROM conversation WHERE id=?",THREAD,id).stream().findFirst().orElse(null); }
    public Conversation lock(long id) { return jdbc.query("SELECT * FROM conversation WHERE id=? FOR UPDATE",THREAD,id).stream().findFirst().orElse(null); }
    public Conversation byItem(long itemId,long buyer) { return jdbc.query("SELECT * FROM conversation WHERE item_id=? AND buyer_id=?",THREAD,itemId,buyer).stream().findFirst().orElse(null); }
    public long create(long item,long buyer,long seller,String title,Instant now) {
        return insert("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(?,?,?,?,?,?)",item,buyer,seller,title,Timestamp.from(now),Timestamp.from(now));
    }
    public List<Conversation> list(long user,long before,int limit) {
        return jdbc.query("SELECT * FROM conversation WHERE (buyer_id=? OR seller_id=?) AND id<? ORDER BY id DESC LIMIT ?",THREAD,user,user,before,limit);
    }
    public long unread(Conversation c,long user) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND sender_id<>? AND id>?",Long.class,c.id(),user,c.buyerId()==user?c.buyerReadId():c.sellerReadId());
    }
    public long totalUnread(long user) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM message m JOIN conversation c ON m.conversation_id=c.id WHERE m.sender_id<>? AND ((c.buyer_id=? AND m.id>c.buyer_read_id) OR (c.seller_id=? AND m.id>c.seller_read_id))",Long.class,user,user,user);
    }
    public Message send(long conversation,long sender,String content,Instant now) {
        long id=insert("INSERT INTO message(conversation_id,sender_id,content,created_at) VALUES(?,?,?,?)",conversation,sender,content,Timestamp.from(now));
        jdbc.update("UPDATE conversation SET last_message_at=? WHERE id=?",Timestamp.from(now),conversation);
        return new Message(id,sender,content,now);
    }
    public List<Message> history(long conversation,long before,long after,int limit) {
        return jdbc.query("SELECT * FROM message WHERE conversation_id=? AND id<? AND id>? ORDER BY id "+(after>0?"ASC":"DESC")+" LIMIT ?",MESSAGE,conversation,before,after,limit);
    }
    public boolean hasMessage(long conversation,long id) { return jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND id=?",Integer.class,conversation,id)==1; }
    public void read(Conversation c,long user,long id) {
        String column=c.buyerId()==user?"buyer_read_id":"seller_read_id";
        jdbc.update("UPDATE conversation SET "+column+"=GREATEST("+column+",?) WHERE id=?",id,c.id());
    }
    private long insert(String sql,Object... values) {
        KeyHolder key=new GeneratedKeyHolder();
        jdbc.update(connection->{PreparedStatement statement=connection.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS); for(int i=0;i<values.length;i++) statement.setObject(i+1,values[i]); return statement;},key);
        return Objects.requireNonNull(key.getKey()).longValue();
    }
}
