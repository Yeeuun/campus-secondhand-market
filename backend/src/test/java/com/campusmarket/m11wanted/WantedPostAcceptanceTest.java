package com.campusmarket.m11wanted;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 求购用户侧与 E 管理端强制关闭联调验收：
 * 用户发布/编辑/关闭/重开本人 closed 帖子正常；管理员强制下架后显示 off_shelf 且不能重开，审计仅一条。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:b-wanted;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql,classpath:m08-category-test-schema.sql",
        "d.scheduler.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WantedPostAcceptanceTest {

    private static final String VALID_BODY = """
            {"title":"求购高数教材","categoryId":1,"conditionExpectation":2,"maxPrice":30.00,"description":"九成新以上，可面交"}
            """;
    private static final String UPDATED_BODY = """
            {"title":"求购考研数学三教材","categoryId":2,"conditionExpectation":3,"maxPrice":45.50,"description":"要求正版，可面交"}
            """;

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    MockMvc mvc;
    @Autowired
    WantedPostModerationService moderation;

    @BeforeEach
    void setup() throws Exception {
        String wanted = Files.readString(Path.of("../database/migrations/V014__m11_wanted_post.sql"));
        jdbc.execute(wanted.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ")
                .replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        jdbc.execute("ALTER TABLE wanted_post ADD COLUMN IF NOT EXISTS condition_expectation TINYINT");
        jdbc.update("DELETE FROM message");
        jdbc.update("DELETE FROM conversation");
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM wanted_post");
        jdbc.update("DELETE FROM `user`");
        jdbc.update("""
                INSERT INTO `user` (id, email, nickname, role, status, registered_at, updated_at)
                VALUES (81, 'admin@mail.szpu.edu.cn', 'Admin', 'admin', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (82, 'buyer@mail.szpu.edu.cn', 'Buyer', 'user', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (83, 'other@mail.szpu.edu.cn', 'Other', 'user', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
    }

    @Test
    @DisplayName("求购发布编辑、close 重开、管理员强制下架、审计一条且禁止用户重开")
    void wantedLifecycleAndAdminOffShelfCannotBeReopened() throws Exception {
        mvc.perform(post("/api/v1/wanted-posts").with(actor(82)).with(csrf())
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buyerId").value(82))
                .andExpect(jsonPath("$.data.status").value("open"))
                .andExpect(jsonPath("$.data.conditionExpectation").value(2))
                .andExpect(jsonPath("$.data.title").value("求购高数教材"));
        long id = jdbc.queryForObject(
                "SELECT id FROM wanted_post WHERE buyer_id = 82 ORDER BY id DESC LIMIT 1", Long.class);

        mvc.perform(get("/api/v1/wanted-posts").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].status").value("open"));

        mvc.perform(put("/api/v1/wanted-posts/" + id).with(actor(82)).with(csrf())
                        .contentType("application/json").content(UPDATED_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("求购考研数学三教材"))
                .andExpect(jsonPath("$.data.conditionExpectation").value(3))
                .andExpect(jsonPath("$.data.maxPrice").value(45.50));
        mvc.perform(put("/api/v1/wanted-posts/" + id).with(actor(83)).with(csrf())
                        .contentType("application/json").content(UPDATED_BODY))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/v1/wanted-posts/" + id + "/close").with(actor(82)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("closed"));
        mvc.perform(get("/api/v1/wanted-posts").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(put("/api/v1/wanted-posts/" + id + "/reopen").with(actor(82)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("open"));

        mvc.perform(put("/api/v1/wanted-posts/" + id + "/close").with(actor(82)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("closed"));

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put("/api/v1/admin/wanted-posts/" + id + "/force-close")
                            .with(actor(81)).with(csrf())
                            .contentType("application/json").content("{\"reason\":\"违规求购\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("off_shelf"));
        }
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'WANTED_POST_FORCE_CLOSED' AND target_id = ?",
                Integer.class, id));

        mvc.perform(get("/api/v1/wanted-posts/" + id).with(actor(82)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("off_shelf"));
        mvc.perform(get("/api/v1/wanted-posts/mine").with(actor(82)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].status").value("off_shelf"));
        mvc.perform(get("/api/v1/wanted-posts").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mvc.perform(put("/api/v1/wanted-posts/" + id + "/reopen").with(actor(82)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WANTED_POST_STATE_CONFLICT"));
        mvc.perform(put("/api/v1/wanted-posts/" + id).with(actor(82)).with(csrf())
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WANTED_POST_STATE_CONFLICT"));
        mvc.perform(put("/api/v1/wanted-posts/" + id + "/close").with(actor(82)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WANTED_POST_STATE_CONFLICT"));
        mvc.perform(put("/api/v1/wanted-posts/" + id + "/reopen").with(actor(83)).with(csrf()))
                .andExpect(status().isForbidden());

        assertEquals("off_shelf", jdbc.queryForObject(
                "SELECT status FROM wanted_post WHERE id = ?", String.class, id));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'WANTED_POST_FORCE_CLOSED' AND target_id = ?",
                Integer.class, id));
    }

    @Test
    @DisplayName("我有闲置，联系买家：复用同一求购帖会话，撮合接口默认返回空列表")
    void contactBuyerCreatesAndReusesWantedConversation() throws Exception {
        mvc.perform(post("/api/v1/wanted-posts").with(actor(82)).with(csrf())
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isOk());
        long id = jdbc.queryForObject(
                "SELECT id FROM wanted_post WHERE buyer_id = 82 ORDER BY id DESC LIMIT 1", Long.class);

        mvc.perform(get("/api/v1/wanted-posts/" + id + "/matches").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        String first = mvc.perform(post("/api/v1/wanted-posts/" + id + "/contact").with(actor(83)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversationId").isNumber())
                .andReturn().getResponse().getContentAsString();
        long conversationId = jdbc.queryForObject(
                "SELECT id FROM conversation WHERE item_id = ? AND buyer_id = 83", Long.class, -id);
        assertEquals(82L, jdbc.queryForObject(
                "SELECT seller_id FROM conversation WHERE id = ?", Long.class, conversationId));
        assertEquals(-id, jdbc.queryForObject(
                "SELECT item_id FROM conversation WHERE id = ?", Long.class, conversationId));

        mvc.perform(post("/api/v1/wanted-posts/" + id + "/contact").with(actor(83)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversationId").value(conversationId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM conversation WHERE item_id = ? AND buyer_id = 83",
                Integer.class, -id));
        assertEquals(true, first.contains("\"conversationId\":" + conversationId));
    }

    @Test
    @DisplayName("求购广场分页返回 items/total/page/pageSize；求购内容含站外联系方式时硬拦截且不落库")
    void wantedPageAndContentRiskHardBlock() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/wanted-posts").with(actor(82)).with(csrf())
                            .contentType("application/json").content(VALID_BODY))
                    .andExpect(status().isOk());
        }

        mvc.perform(get("/api/v1/wanted-posts/page").param("page", "1").param("size", "2").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2));
        mvc.perform(get("/api/v1/wanted-posts/page").param("page", "2").param("size", "2").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1));
        // 页大小上限 50，越界自动收敛，不报错
        mvc.perform(get("/api/v1/wanted-posts/page").param("page", "1").param("size", "999").with(actor(83)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pageSize").value(50));

        String risky = """
                {"title":"求购蓝牙耳机","categoryId":1,"conditionExpectation":2,"maxPrice":50.00,"description":"加微信 abc12345 私聊"}
                """;
        mvc.perform(post("/api/v1/wanted-posts").with(actor(82)).with(csrf())
                        .contentType("application/json").content(risky))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM wanted_post", Integer.class));

        long id = jdbc.queryForObject(
                "SELECT id FROM wanted_post WHERE buyer_id = 82 ORDER BY id DESC LIMIT 1", Long.class);
        String riskyUpdate = """
                {"title":"求购蓝牙耳机","categoryId":1,"conditionExpectation":2,"maxPrice":50.00,"description":"详情见 https://shop.example.com/item"}
                """;
        mvc.perform(put("/api/v1/wanted-posts/" + id).with(actor(82)).with(csrf())
                        .contentType("application/json").content(riskyUpdate))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertEquals("求购高数教材", jdbc.queryForObject(
                "SELECT title FROM wanted_post WHERE id = ?", String.class, id));
    }

    @Test
    @DisplayName("管理端分页浏览求购帖：按状态过滤、倒序、总数一致，非法状态返回 400")
    void adminCanBrowseWantedPostsForManualReview() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/wanted-posts").with(actor(82)).with(csrf())
                            .contentType("application/json").content(VALID_BODY))
                    .andExpect(status().isOk());
        }
        long newest = jdbc.queryForObject("SELECT MAX(id) FROM wanted_post", Long.class);
        jdbc.update("UPDATE wanted_post SET status = 'off_shelf' WHERE id = ?", newest);

        var all = moderation.list(null, 1, 2);
        assertEquals(3, all.total());
        assertEquals(2, all.items().size());
        assertEquals(newest, all.items().get(0).id());

        var open = moderation.list("open", 1, 20);
        assertEquals(2, open.total());
        assertEquals(2, moderation.count("OPEN"));

        var offShelf = moderation.list("off_shelf", 1, 20);
        assertEquals(1, offShelf.total());
        assertEquals("off_shelf", offShelf.items().get(0).status());
        assertEquals(82L, offShelf.items().get(0).buyerId());
        assertEquals("求购高数教材", offShelf.items().get(0).title());
        assertEquals(0, offShelf.items().get(0).maxPrice().compareTo(new BigDecimal("30.00")));
        assertEquals(1L, offShelf.items().get(0).categoryId());
        // 空白状态按“全部”处理，与前端下拉未选一致
        assertEquals(3, moderation.list("  ", 1, 20).total());

        BizException invalid = assertThrows(BizException.class, () -> moderation.list("deleted", 1, 20));
        assertEquals(ErrorCode.INVALID_INPUT, invalid.getErrorCode());

        // 页大小越界收敛到上限，页码越界返回空列表而不是报错
        assertEquals(50, moderation.list(null, 1, 999).pageSize());
        assertTrue(moderation.list(null, 9, 20).items().isEmpty());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor actor(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentUserService.Principal(id), null, List.of()));
    }
}