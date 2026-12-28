package com.campusmarket.m14customer.adapter;

import com.campusmarket.m14customer.config.M14Properties;
import com.campusmarket.m14customer.service.*;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.dto.ItemDetailVO;
import com.campusmarket.m05message.dto.MessageViews;
import com.campusmarket.m05message.service.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class M14ContextAdapterTest {
    ItemService items = mock(ItemService.class);
    MessageService messages = mock(MessageService.class);
    UserDirectoryService users = mock(UserDirectoryService.class);
    M14ContextAdapter adapter = new M14ContextAdapter(items, messages, users, new M14Properties(500,5,500,2,8,5));

    MessageViews.Thread thread() {
        return new MessageViews.Thread(20,10,"商品","on_sale",null,null,true,
                new UserDirectoryService.User(3,"卖方",null,"active","user"),0,Instant.now(),"",false,null);
    }
    MessageViews.Message msg(long id, long sender, String text, String type) {
        return new MessageViews.Message(id,sender,text,Instant.now(),type);
    }
    @Test void eligibilityCountsBeyondContextLimitAndPreservesOrder() {
        when(messages.history(20,null,null,50)).thenReturn(new MessageViews.History(thread(),
                List.of(msg(3,2,"三", "text"),msg(4,3,"四","text"),msg(5,2,"五","text")),3L,true));
        when(messages.history(20,3L,null,50)).thenReturn(new MessageViews.History(thread(),
                List.of(msg(1,2,"一","text"),msg(2,3,"二","text")),null,false));
        var result = adapter.conversation(20,2,CustomerContext.Read.SUMMARY);
        assertTrue(result.eligible()); assertTrue(result.truncated());
        assertEquals(List.of(new CustomerContext.Message(false,"四"),new CustomerContext.Message(true,"五")), result.recent());
        assertEquals(10L, result.itemId());
    }
    @Test void noticesDoNotCountAndUnauthorizedIsRejected() {
        when(messages.history(20,null,null,50)).thenReturn(new MessageViews.History(thread(),
                List.of(msg(1,2,"系统通知","system_notice"),msg(2,2,"你好","text")),null,false));
        assertFalse(adapter.conversation(20,2,CustomerContext.Read.ELIGIBILITY).eligible());
        when(messages.history(21,null,null,1)).thenThrow(new M05Exception(403,"FORBIDDEN","denied"));
        assertEquals(403, assertThrows(M14Exception.class,
                () -> adapter.conversation(21,2,CustomerContext.Read.IDENTITY)).status());
    }
    @Test void rejectsRestrictedOrSoldProduct() {
        var detail = new ItemDetailVO();
        detail.setId(10L); detail.setStatus("sold");
        when(items.detail(10L,2L,false)).thenReturn(detail);
        assertEquals(403, assertThrows(M14Exception.class, () -> adapter.publicItem(10,2)).status());
        detail.setStatus("on_sale"); detail.setRestricted(true);
        assertEquals(403, assertThrows(M14Exception.class, () -> adapter.publicItem(10,2)).status());
    }
}
