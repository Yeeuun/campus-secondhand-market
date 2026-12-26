package com.campusmarket.m14customer.service;

import com.campusmarket.common.ai.*;
import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m14customer.config.M14Properties;
import com.campusmarket.m14customer.dto.CustomerDtos.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Explicit opt-in only. Uses synthetic data and at most two provider requests. */
@EnabledIfEnvironmentVariable(named = "M14_REAL_AI_TEST", matches = "true")
class M14RealAiAcceptanceTest {
    @Test void syntheticChatAndSummary() {
        String key = System.getenv("DEEPSEEK_API_KEY");
        assertTrue(key != null && !key.isBlank(), "DEEPSEEK_API_KEY is required");
        var json = new ObjectMapper();
        var model = new AiProperties.Model("https://api.deepseek.com/chat/completions", "deepseek-flash",
                key, 8000, 60, 3, 30000, false, true);
        var gateway = new DefaultAiGateway(new AiProperties(java.util.Map.of("m14", "deepseek"),
                java.util.Map.of("deepseek", model)), json);
        var identity = mock(CurrentUserService.class);
        when(identity.requireCurrentUser()).thenReturn(new Account(2, "synthetic@example.invalid", "测试用户", null, "user", "active", null, null));
        var context = mock(CustomerContext.class);
        var conversation = new CustomerContext.Conversation(20, 10L, true, false, List.of(
                new CustomerContext.Message(true, "价格100元可以吗？"),
                new CustomerContext.Message(false, "100元可以，周三下午图书馆门口见。"),
                new CustomerContext.Message(true, "好的，周三下午图书馆门口见。")), List.of());
        when(context.conversation(20, 2, CustomerContext.Read.IDENTITY)).thenReturn(conversation);
        when(context.conversation(20, 2, CustomerContext.Read.SUMMARY)).thenReturn(conversation);
        when(context.publicItem(10, 2)).thenReturn(new CustomerContext.Item(10, "台灯", new java.math.BigDecimal("100"), 3, "可用", "on_sale"));
        var privacy = new M14Privacy();
        var service = new CustomerService(identity, context, gateway, new M14Properties(500,10,500,100,10000,5),
                privacy, new PublicRules(), new ModelOutput(json, privacy), json);
        var answer = service.ask(new Question(10L, "商品标价是多少？", 20L, "CONVERSATION"));
        assertFalse(answer.degraded(), () -> "Chat degraded: " + answer.reason());
        var summary = service.summarize(new SummaryRequest(20L));
        assertFalse(summary.degraded(), () -> "Summary degraded: " + summary.reason());
        assertNotNull(summary.price());
    }
    @Test void syntheticConversationAndFollowUp() {
        String key = System.getenv("DEEPSEEK_API_KEY");
        assertTrue(key != null && !key.isBlank(), "DEEPSEEK_API_KEY is required");
        var json = new ObjectMapper();
        var model = new AiProperties.Model("https://api.deepseek.com/chat/completions", "deepseek-flash",
                key, 8000, 60, 3, 30000, false, true);
        var gateway = new DefaultAiGateway(new AiProperties(java.util.Map.of("m14", "deepseek"),
                java.util.Map.of("deepseek", model)), json);
        var identity = mock(CurrentUserService.class);
        when(identity.requireCurrentUser()).thenReturn(new Account(2, "synthetic@example.invalid", "测试用户", null, "user", "active", null, null));
        var privacy = new M14Privacy();
        var service = new CustomerService(identity, mock(CustomerContext.class), gateway,
                new M14Properties(500,10,500,100,10000,5), privacy, new PublicRules(), new ModelOutput(json, privacy), json);
        var first = service.ask(new Question(null, "购买前可以先联系卖家吗？", null, "HOME"));
        assertFalse(first.degraded(), () -> "First request degraded: " + first.reason());
        assertNotNull(first.answer());
        var second = service.ask(new Question(null, "那之后如何提交购买申请？", null, "HOME",
                List.of(new Turn("购买前可以先联系卖家吗？", first.answer()))));
        assertFalse(second.degraded(), () -> "Follow-up degraded: " + second.reason());
        assertNotNull(second.answer());
    }
}
