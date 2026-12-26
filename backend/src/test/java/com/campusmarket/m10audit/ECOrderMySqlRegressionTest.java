package com.campusmarket.m10audit;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.sql.init.mode=never", "m04.order.enabled=true",
        "m04.order.auto-complete.initial-delay-ms=3600000", "d.scheduler.enabled=false",
        "m10.model.provider=local", "m10.local-model.mode=success"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "EC_MYSQL_TEST_URL", matches = "jdbc:mysql://127[.]0[.]0[.]1:[0-9]+/sprint2_ec_repro_test(_[a-z0-9]{1,20})?([?].*)?")
class ECOrderMySqlRegressionTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url=System.getenv("EC_MYSQL_TEST_URL");
        String user=System.getenv("EC_MYSQL_TEST_USER");
        String password=System.getenv("EC_MYSQL_TEST_PASSWORD");
        if(url==null || !url.matches("jdbc:mysql://127[.]0[.]0[.]1:[0-9]+/sprint2_ec_repro_test(_[a-z0-9]{1,20})?([?].*)?")
                || user==null || user.isBlank() || password==null || password.isBlank())
            throw new IllegalStateException("Dedicated EC MySQL test credentials required");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.username", () -> user);
        registry.add("spring.datasource.password", () -> password);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AiAuditIntake audits;
    @Autowired AiAuditRepository records;
    @Autowired ApplicationEventPublisher events;

    @Test
    void ordersBlockOnlyNewActionsAndAdminCancellationRestoresItem() throws Exception {
        assertTrue(jdbc.queryForObject("SELECT DATABASE()", String.class).matches("sprint2_ec_repro_test(_[a-z0-9]{1,20})?"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM `user`", Integer.class));
        for (long id : List.of(101L, 102L, 103L)) {
            jdbc.update("INSERT INTO `user`(id,email,nickname,role,registered_at,updated_at) VALUES (?,?,?,?,NOW(6),NOW(6))",
                    id, id + "@mail.szpu.edu.cn", "Synthetic " + id, id == 103 ? "admin" : "user");
        }
        for (long item = 11; item <= 15; item++) {
            jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status,audit_status) VALUES (?,101,1,'test',10,1,'on_sale','approved')", item);
            jdbc.update("INSERT INTO item_image(item_id,url,is_cover) VALUES (?,'/uploads/synthetic.jpg',1)", item);
            jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES (?,102,101,'test',NOW(6),NOW(6))", item);
        }

        long pending = create(11);
        long cancel = accepted(12);
        long complete = accepted(13);
        long protectedOrder = accepted(14);
        for (long[] pair : new long[][]{{101,102},{102,101}}) {
            mvc.perform(post("/api/v1/blocks").with(actor(pair[0])).with(csrf())
                    .contentType("application/json").content(json.writeValueAsString(Map.of("blockedId", pair[1]))))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/orders").with(actor(102)).with(csrf()).contentType("application/json")
                .content(orderBody(15))).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        mvc.perform(put("/api/v1/orders/{id}/accept", pending).with(actor(101)).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        assertEquals("pending_confirm", orderStatus(pending));
        change(cancel, "cancel", 102, "cancelled");
        change(complete, "complete", 102, "pending_trade");
        change(complete, "complete", 101, "completed");
        System.out.println("PASS 1: MySQL blocks create/accept and preserves cancel/complete");

        long conversation = jdbc.queryForObject("SELECT id FROM conversation WHERE item_id=14", Long.class);
        String high = "m05:" + conversation + ":201";
        audits.submit(AiAuditIntake.Target.conversation, conversation, high, "synthetic", List.of());
        await("notice delivery", high, () -> count("SELECT COUNT(*) FROM message WHERE event_key LIKE ?", "m05-risk:" + high + ":%") == 2);
        assertEquals("pending_trade", orderStatus(protectedOrder));
        String timeoutKey = "m05:" + conversation + ":202";
        var timeout = new AsyncAiAuditIntake(new LocalAuditModel("timeout"), records, events);
        try {
            timeout.submit(AiAuditIntake.Target.conversation, conversation, timeoutKey, "synthetic", List.of());
            await("manual review", timeoutKey, () -> count("SELECT COUNT(*) FROM ai_audit_record WHERE source_key=? AND status='degraded' AND summary LIKE '%超时%'", timeoutKey) == 1);
            assertEquals("pending_trade", orderStatus(protectedOrder));
            assertEquals(0, count("SELECT COUNT(*) FROM message WHERE event_key LIKE ?", "m05-risk:" + timeoutKey + ":%"));
        } finally { timeout.stop(); }
        System.out.println("PASS 2: high-risk notice and real timeout leave the order pending_trade");

        mvc.perform(post("/api/v1/admin/orders/{id}/cancel", protectedOrder).with(actor(103)).with(csrf())
                .contentType("application/json").content("{\"reason\":\"synthetic admin cancellation\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("cancelled"));
        assertEquals("cancelled", orderStatus(protectedOrder));
        assertEquals("on_sale", jdbc.queryForObject("SELECT status FROM item WHERE id=14", String.class));
        assertEquals(List.of(101L,102L), jdbc.queryForList(
                "SELECT recipient_id FROM message WHERE event_key LIKE ? ORDER BY recipient_id", Long.class,
                "order:" + protectedOrder + ":ADMIN_CANCELLED:%"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_log WHERE actor_id=103 AND action='ORDER_CANCELLED' AND target_id=? AND reason='synthetic admin cancellation'", protectedOrder));
        System.out.println("PASS 3: admin cancellation restores item, writes both notices and one audit");
    }

    private int count(String sql, Object value) { return jdbc.queryForObject(sql, Integer.class, value); }
    private String orderStatus(long id) { return jdbc.queryForObject("SELECT status FROM trade_order WHERE id=?", String.class, id); }
    private long accepted(long item) throws Exception {
        long id = create(item);
        change(id, "accept", 101, "pending_trade");
        return id;
    }
    private long create(long item) throws Exception {
        var result = mvc.perform(post("/api/v1/orders").with(actor(102)).with(csrf())
                .contentType("application/json").content(orderBody(item)))
                .andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("orderId").asLong();
    }
    private String orderBody(long item) throws Exception {
        return json.writeValueAsString(Map.of("itemId", item, "appointPlace", "synthetic",
                "appointTime", LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusHours(2).withNano(0).toString()));
    }
    private void change(long id, String action, long actor, String state) throws Exception {
        mvc.perform(put("/api/v1/orders/{id}/" + action, id).with(actor(actor)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value(state));
    }
    private static RequestPostProcessor actor(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(id), null, List.of()));
    }
    private void await(String label, String sourceKey, java.util.function.BooleanSupplier condition) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!condition.getAsBoolean() && System.nanoTime() < until) Thread.sleep(100);
        assertTrue(condition.getAsBoolean(), () -> label + "; audit=" + jdbc.queryForList(
                "SELECT status,risk_level,summary FROM ai_audit_record WHERE source_key=?", sourceKey)
                + "; noticeCount=" + count("SELECT COUNT(*) FROM message WHERE event_key LIKE ?", "m05-risk:" + sourceKey + ":%")
                + "; inspect M10 result storage and delivery errors in test logs");
    }
}
