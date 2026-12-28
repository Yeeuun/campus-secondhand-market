package com.campusmarket.m14customer.adapter;

import com.campusmarket.m14customer.config.M14Properties;
import com.campusmarket.m14customer.service.CustomerContext;
import com.campusmarket.m14customer.service.M14Exception;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m05message.service.MessageService;
import com.campusmarket.m05message.service.M05Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

/** Uses M02 visibility and M05 participant-checked history; never queries their tables directly. */
@Component
public class M14ContextAdapter implements CustomerContext {
    private final ItemService items;
    private final MessageService messages;
    private final UserDirectoryService users;
    private final M14Properties limits;
    public M14ContextAdapter(ItemService items, MessageService messages, UserDirectoryService users, M14Properties limits) {
        this.items = items; this.messages = messages; this.users = users; this.limits = limits;
    }

    @Override public Item publicItem(long itemId, long actor) {
        try {
            var detail = items.detail(itemId, actor, false);
            if (detail.isRestricted() || !"on_sale".equals(detail.getStatus())) throw M14Exception.forbidden();
            var seller = detail.getSeller();
            var names = seller == null || seller.nickname() == null ? List.<String>of() : List.of(seller.nickname());
            return new Item(detail.getId(), detail.getTitle(), detail.getPrice(), detail.getCondition(),
                    detail.getDescription(), detail.getStatus(), names);
        } catch (BizException e) {
            if (e.getErrorCode().status().value() == 404)
                throw new M14Exception(404, "ITEM_NOT_FOUND", "商品不存在");
            if (e.getErrorCode().status().value() == 403) throw M14Exception.forbidden();
            throw M14Exception.unavailable();
        }
    }

    @Override public Conversation conversation(long id, long actor, Read read) {
        try {
            Long before = null;
            Long itemId = null;
            boolean eligible = false, truncated = false;
            long count = 0, chars = 0;
            var recent = new ArrayList<Message>();
            var names = new ArrayList<String>();
            while (true) {
                var page = messages.history(id, before, null, read == Read.IDENTITY ? 1 : 50);
                var thread = page.conversation();
                if (before == null) {
                    itemId = thread.itemId() > 0 ? thread.itemId() : null;
                    var self = users.find(actor);
                    if (self != null && self.nickname() != null) names.add(self.nickname());
                    if (thread.peer() != null && thread.peer().nickname() != null) names.add(thread.peer().nickname());
                }
                if (read == Read.IDENTITY) break;
                var rows = page.items();
                // M05 returns each page in chronological order. Collect newest ordinary messages first.
                for (int i = rows.size() - 1; i >= 0; i--) {
                    var row = rows.get(i);
                    if (!"text".equals(row.msgType()) || row.senderId() == null || row.content() == null) continue;
                    boolean fromBuyer;
                    if (row.senderId() == actor) fromBuyer = thread.buyer();
                    else if (thread.peer() != null && row.senderId() == thread.peer().id()) fromBuyer = !thread.buyer();
                    else continue;
                    count++;
                    chars += row.content().codePointCount(0, row.content().length());
                    if (read == Read.SUMMARY && recent.size() < limits.summaryMaxMessages())
                        recent.add(new Message(fromBuyer, row.content()));
                    else if (read == Read.SUMMARY) truncated = true;
                }
                eligible = count >= limits.summaryMinMessages() || chars >= limits.summaryMinCharacters();
                if (read == Read.ELIGIBILITY && eligible) break;
                if (read == Read.SUMMARY && recent.size() >= limits.summaryMaxMessages() && eligible) {
                    truncated |= page.hasMore();
                    break;
                }
                if (!page.hasMore()) break;
                Long next = page.nextBeforeId();
                if (next == null || (before != null && next >= before)) throw M14Exception.unavailable();
                before = next;
            }
            Collections.reverse(recent);
            // Keep the newest characters, preserving Unicode code points and speaker labels.
            int remaining = limits.summaryMaxCharacters();
            var bounded = new ArrayList<Message>();
            for (int i = recent.size() - 1; i >= 0; i--) {
                var message = recent.get(i);
                int length = message.text().codePointCount(0, message.text().length());
                if (length > remaining) {
                    truncated = true;
                    if (remaining > 0) {
                        int start = message.text().offsetByCodePoints(0, length - remaining);
                        bounded.add(new Message(message.buyer(), message.text().substring(start)));
                    }
                    break;
                }
                bounded.add(message);
                remaining -= length;
            }
            Collections.reverse(bounded);
            return new Conversation(id, itemId, eligible, truncated, List.copyOf(bounded), List.copyOf(names));
        } catch (M05Exception e) {
            if (e.status() == 404) throw new M14Exception(404, "CONVERSATION_NOT_FOUND", "会话不存在");
            if (e.status() == 403) throw M14Exception.forbidden();
            throw M14Exception.unavailable();
        }
    }
}
