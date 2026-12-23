package com.campusmarket.m05message.service;

import com.campusmarket.m01auth.service.*;
import com.campusmarket.m01auth.service.UserDirectoryService.User;
import com.campusmarket.m05message.dto.MessageViews;
import com.campusmarket.m05message.entity.Conversation;
import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m13block.service.BlockService;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class MessageService {
    private final CurrentUserService identity;
    private final UserDirectoryService users;
    private final ItemMessagingQuery items;
    private final MessageRepository repository;
    private final ContactPolicy contacts;
    private final BlockService blocks;
    private final MessageRiskService risk;
    private final Clock clock;
    public MessageService(CurrentUserService identity,UserDirectoryService users,ItemMessagingQuery items,MessageRepository repository,ContactPolicy contacts,BlockService blocks,Clock clock,MessageRiskService risk) {
        this.identity=identity;this.users=users;this.items=items;this.repository=repository;this.contacts=contacts;this.blocks=blocks;this.clock=clock;this.risk=risk;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public MessageViews.Thread create(long itemId) {
        long actor=identity.requireCurrentUserId();
        if(itemId<=0) throw invalid();
        var item=items.lock(itemId);
        if(item==null) throw new M05Exception(404,"ITEM_NOT_FOUND","商品不存在或不可咨询");
        if(item.sellerId()==actor) throw new M05Exception(400,"SELF_CONVERSATION","不能咨询自己的商品");
        lockUsers(actor,item.sellerId());
        checkBlock(actor,item.sellerId());
        Conversation existing=repository.byItem(itemId,actor);
        if(existing!=null) return view(existing,actor);
        if(!"on_sale".equals(item.status())) throw new M05Exception(409,"ITEM_NOT_OPEN","当前商品不开放新会话");
        if(!active(users.find(item.sellerId()))) throw new M05Exception(409,"CONVERSATION_READ_ONLY","对方账号不可用");
        long id=repository.create(item.id(),actor,item.sellerId(),item.title(),clock.instant());
        return view(repository.find(id),actor);
    }
    /**
     * 求购帖联系买家：不关联具体商品，以 -wantedPostId 作为会话业务键（conversation.item_id），
     * 发起联系的卖家作为 buyer_id、求购发布人作为 seller_id，同一求购帖与同一卖家复用一条会话。
     */
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public MessageViews.Thread createForWanted(long wantedPostId,long wantedBuyerId,String wantedTitle) {
        long actor=identity.requireCurrentUserId();
        if(wantedPostId<=0 || wantedBuyerId<=0) throw invalid();
        if(wantedBuyerId==actor) throw new M05Exception(400,"SELF_CONVERSATION","不能联系自己的求购帖");
        lockUsers(actor,wantedBuyerId);
        checkBlock(actor,wantedBuyerId);
        long wantedKey=-wantedPostId;
        Conversation existing=repository.byItem(wantedKey,actor);
        if(existing!=null) return view(existing,actor);
        if(!active(users.find(wantedBuyerId))) throw new M05Exception(409,"CONVERSATION_READ_ONLY","对方账号不可用");
        String safeTitle=(wantedTitle==null||wantedTitle.isBlank())?"求购商品":wantedTitle.trim();
        String title=safeTitle.length()>240?safeTitle.substring(0,240):safeTitle;
        long id=repository.create(wantedKey,actor,wantedBuyerId,"求购："+title,clock.instant());
        return view(repository.find(id),actor);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public MessageViews.Threads list(Long beforeId,int limit) {
        long actor=identity.requireCurrentUserId(); validatePage(beforeId,null,limit);
        var rows=repository.list(actor,beforeId==null?Long.MAX_VALUE:beforeId,limit+1);
        boolean more=rows.size()>limit; if(more) rows=rows.subList(0,limit);
        var views=rows.stream().map(c->view(c,actor)).toList();
        return new MessageViews.Threads(views,more?rows.get(rows.size()-1).id():null,repository.totalUnread(actor));
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public MessageViews.Message send(long id,String input) {
        long actor=identity.requireCurrentUserId(); Conversation initial=participant(id,actor);
        var item=initial.itemId()>0?items.lock(initial.itemId()):null;
        lockUsers(initial.buyerId(),initial.sellerId());
        checkBlock(initial.buyerId(),initial.sellerId());
        Conversation c=repository.lock(id);
        String reason=reason(c,item);
        if(reason!=null) throw new M05Exception(409,"CONVERSATION_READ_ONLY","会话只读："+reason);
        String content=contacts.validate(input);
        var now=clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var message=repository.send(id,actor,content,now);
        risk.examine(id,actor,message.id(),content,now,List.of());
        return message;
    }
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED)
    public MessageViews.History history(long id,Long before,Long after,int limit) {
        long actor=identity.requireCurrentUserId(); Conversation c=participant(id,actor); validatePage(before,after,limit);
        var rows=new ArrayList<>(repository.history(id,actor,before==null?Long.MAX_VALUE:before,after==null?0:after,limit+1));
        boolean more=rows.size()>limit; if(more) rows.remove(rows.size()-1);
        if(after==null) Collections.reverse(rows);
        return new MessageViews.History(view(c,actor),rows,more&&after==null?rows.get(0).id():null,more);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void read(long id,long messageId) {
        long actor=identity.requireCurrentUserId(); participant(id,actor); Conversation c=repository.lock(id);
        if(messageId<=0 || !repository.hasMessage(id,actor,messageId)) throw invalid();
        repository.read(c,actor,messageId);
    }
    private Conversation participant(long id,long actor) {
        Conversation c=repository.find(id);
        if(c==null) throw new M05Exception(404,"CONVERSATION_NOT_FOUND","会话不存在");
        if(c.buyerId()!=actor && c.sellerId()!=actor) throw new M05Exception(403,"FORBIDDEN","仅会话双方可以访问");
        return c;
    }
    private void lockUsers(long a,long b) {
        users.lock(Math.min(a,b)); users.lock(Math.max(a,b));
        identity.requireCurrentUserId(); // Recheck actor after waiting for the account locks.
    }
    private void checkBlock(long a,long b) {
        if(blocks.isEitherBlocked(a,b)) throw new M05Exception(409,"USER_BLOCKED","对方或您已设置屏蔽，无法继续交互");
    }
    private MessageViews.Thread view(Conversation c,long actor) {
        if(c.itemId()<0) {
            String reason=reason(c,null);
            return new MessageViews.Thread(c.id(),c.itemId(),c.itemTitle(),"wanted",null,null,actor==c.buyerId(),
                    users.find(actor==c.buyerId()?c.sellerId():c.buyerId()),repository.unread(c,actor),
                    c.lastMessageAt(),repository.preview(c.id(),actor),reason!=null,reason);
        }
        ItemMessagingQuery.Item item;
        try { item=items.find(c.itemId()); } catch(M05Exception unavailable) { item=null; }
        String reason=reason(c,item);
        return new MessageViews.Thread(c.id(),c.itemId(),item==null?c.itemTitle():item.title(),item==null?"unavailable":item.status(),item==null?null:item.thumbnailUrl(),item==null?null:item.price(),actor==c.buyerId(),
                users.find(actor==c.buyerId()?c.sellerId():c.buyerId()),repository.unread(c,actor),c.lastMessageAt(),repository.preview(c.id(),actor),reason!=null,reason);
    }
    private String reason(Conversation c,ItemMessagingQuery.Item item) {
        if(!active(users.find(c.buyerId())) || !active(users.find(c.sellerId()))) return "ACCOUNT_UNAVAILABLE";
        if(blocks.isEitherBlocked(c.buyerId(),c.sellerId())) return "USER_BLOCKED";
        if(c.itemId()<0) return null;
        if(item==null || item.sellerId()!=c.sellerId()) return "ITEM_UNAVAILABLE";
        if("off_shelf".equals(item.status())) return "ITEM_OFF_SHELF";
        if(!Set.of("on_sale","sold").contains(item.status())) return "ITEM_UNAVAILABLE";
        return null;
    }
    private boolean active(User user) { return user!=null && "active".equals(user.status()); }
    private void validatePage(Long before,Long after,int limit) {
        if(limit<1||limit>50||(before!=null&&before<=0)||(after!=null&&after<=0)||(before!=null&&after!=null)) throw invalid();
    }
    private M05Exception invalid() { return new M05Exception(400,"INVALID_INPUT","请求参数不合法"); }
}
