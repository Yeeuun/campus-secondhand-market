package com.campusmarket.m11wanted;

import com.campusmarket.m05message.service.MessageService;
import org.springframework.stereotype.Component;

/** M05 会话适配器：仅通过 MessageService 公开方法发起求购联系，不直接读写 conversation 表。 */
@Component
public class M11WantedConversationAdapter implements WantedConversationPort {

    private final MessageService messageService;

    public M11WantedConversationAdapter(MessageService messageService) {
        this.messageService = messageService;
    }

    @Override
    public long contactBuyer(long wantedPostId, long buyerId, String wantedTitle) {
        return messageService.createForWanted(wantedPostId, buyerId, wantedTitle).id();
    }
}