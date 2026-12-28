package com.campusmarket.m05message.dto;

import java.time.Instant;
import java.util.List;
import com.campusmarket.m01auth.service.UserDirectoryService.User;

public final class MessageViews {
    private MessageViews() {}
    public record Message(long id,Long senderId,String content,Instant createdAt,String msgType,boolean riskNotice) {
        public Message(long id,Long senderId,String content,Instant createdAt,String msgType) {
            this(id,senderId,content,createdAt,msgType,false);
        }
    }
    public record Thread(long id,long itemId,String itemTitle,String itemStatus,String itemThumbnailUrl,java.math.BigDecimal itemPrice,boolean buyer,User peer,
                         long unreadCount,Instant lastMessageAt,String lastMessagePreview,boolean readOnly,String readOnlyReason) {}
    public record Threads(List<Thread> items,Long nextBeforeId,long totalUnread) {}
    public record History(Thread conversation,List<Message> items,Long nextBeforeId,boolean hasMore) {}
}
