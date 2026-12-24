package com.campusmarket.m02item;

import com.campusmarket.m01auth.service.CurrentUserService;
import java.util.ArrayList;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SRS V2.11 M13 可见性：普通商品列表与搜索结果中，存在任一方向拉黑关系的双方互不可见，
 * 排除必须作用在 SQL 层以保证分页与 total 一致；解除拉黑后按原条件恢复；
 * 详情（含历史订单/会话/收藏直达）不受影响，互动限制仍由 M04/M05 校验。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:b-list-block;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql,classpath:m08-category-test-schema.sql",
        "d.scheduler.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ItemListBlockVisibilityTest {

    private static final long VIEWER = 10L;
    private static final long BLOCKED_SELLER = 20L;
    private static final long OTHER_SELLER = 30L;

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    MockMvc mvc;

    @BeforeEach
    void seed() {
        jdbc.execute("DELETE FROM user_block");
        jdbc.execute("DELETE FROM item_image");
        jdbc.execute("DELETE FROM item");
        jdbc.execute("DELETE FROM `user`");
        for (long id : List.of(VIEWER, BLOCKED_SELLER, OTHER_SELLER)) {
            jdbc.update("INSERT INTO `user`(id,email,nickname,role,registered_at,updated_at)"
                    + " VALUES (?,?,?,?,NOW(6),NOW(6))", id, "u" + id + "@campus.edu", "用户" + id, "user");
        }
        jdbc.execute("MERGE INTO category(id,name,level,sort_order,enabled) KEY(id)"
                + " VALUES (1,'测试分类',1,0,TRUE)");
        // 拉黑卖家 2 件（标题都含「台灯」，便于验证关键词检索同样过滤）
        item(BLOCKED_SELLER, "台灯 A", 30);
        item(BLOCKED_SELLER, "台灯 B", 40);
        // 无关卖家 2 件 + 查看者自己 1 件
        item(OTHER_SELLER, "台灯 C", 50);
        item(OTHER_SELLER, "鼠标 D", 60);
        item(VIEWER, "键盘 E", 70);
    }

    private void item(long sellerId, String title, int price) {
        jdbc.update("INSERT INTO item(seller_id,category_id,title,price,`condition`,description,status,audit_status)"
                        + " VALUES (?,1,?,?,1,'desc','on_sale','approved')",
                sellerId, title, price);
    }

    private void block(long blocker, long blocked) {
        jdbc.update("INSERT INTO user_block(blocker_id,blocked_id) VALUES (?,?)", blocker, blocked);
    }

    private static RequestPostProcessor actor(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentUserService.Principal(id), null, List.of()));
    }

    private List<String> titles(long viewer, String extraQuery) throws Exception {
        String body = mvc.perform(get("/api/v1/items?page=1&pageSize=50" + extraQuery).with(actor(viewer)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> titles = new ArrayList<>();
        new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).path("data").path("items")
                .forEach(node -> titles.add(node.path("title").asText()));
        return titles;
    }

    @Test
    @DisplayName("无拉黑关系时列表展示全部在售商品")
    void baselineShowsEverything() throws Exception {
        List<String> titles = titles(VIEWER, "");
        assertEquals(5, titles.size());
        assertTrue(titles.contains("台灯 A"));
    }

    @Test
    @DisplayName("单向拉黑：双方列表互不展示对方商品，无关卖家不受影响")
    void oneWayBlockHidesBothDirections() throws Exception {
        block(VIEWER, BLOCKED_SELLER);

        List<String> viewerTitles = titles(VIEWER, "");
        assertFalse(viewerTitles.contains("台灯 A"));
        assertFalse(viewerTitles.contains("台灯 B"));
        assertTrue(viewerTitles.contains("台灯 C"));
        assertEquals(3, viewerTitles.size());

        // 反向：被拉黑方同样看不到查看者的商品
        List<String> sellerTitles = titles(BLOCKED_SELLER, "");
        assertFalse(sellerTitles.contains("键盘 E"));
        assertTrue(sellerTitles.contains("台灯 A"));
        assertTrue(sellerTitles.contains("台灯 C"));
    }

    @Test
    @DisplayName("双向拉黑：双方互不可见，解除后按原条件恢复")
    void mutualBlockAndUnblockRestores() throws Exception {
        block(VIEWER, BLOCKED_SELLER);
        block(BLOCKED_SELLER, VIEWER);
        assertEquals(3, titles(VIEWER, "").size());
        assertFalse(titles(BLOCKED_SELLER, "").contains("键盘 E"));

        // 只解除一个方向仍然互不可见
        jdbc.update("DELETE FROM user_block WHERE blocker_id=? AND blocked_id=?", VIEWER, BLOCKED_SELLER);
        assertFalse(titles(VIEWER, "").contains("台灯 A"));

        // 全部解除后恢复
        jdbc.update("DELETE FROM user_block WHERE blocker_id=? AND blocked_id=?", BLOCKED_SELLER, VIEWER);
        List<String> restored = titles(VIEWER, "");
        assertEquals(5, restored.size());
        assertTrue(restored.contains("台灯 A"));
    }

    @Test
    @DisplayName("分页与 total 按过滤后集合计算，翻页不会漏出被拉黑卖家的商品")
    void paginationAndTotalFollowFilteredSet() throws Exception {
        for (int i = 0; i < 8; i++) {
            item(BLOCKED_SELLER, "台灯 X" + i, 80 + i);
        }
        block(VIEWER, BLOCKED_SELLER);

        String body = mvc.perform(get("/api/v1/items?page=1&pageSize=2").with(actor(VIEWER)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var data = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).path("data");
        assertEquals(3, data.path("total").asInt());
        assertEquals(2, data.path("items").size());
        data.path("items").forEach(node -> assertFalse(node.path("title").asText().startsWith("台灯 A")));

        String page2 = mvc.perform(get("/api/v1/items?page=2&pageSize=2").with(actor(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        assertFalse(page2.contains("台灯 A"));
    }

    @Test
    @DisplayName("关键词检索同样过滤，详情仍可正常打开")
    void keywordSearchFilteredButDetailStillVisible() throws Exception {
        block(VIEWER, BLOCKED_SELLER);

        String body = mvc.perform(get("/api/v1/items?keyword=台灯&page=1&pageSize=50").with(actor(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("台灯 C"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("台灯 A"));

        Long blockedItemId = jdbc.queryForObject(
                "SELECT id FROM item WHERE seller_id=? AND title='台灯 A'", Long.class, BLOCKED_SELLER);
        mvc.perform(get("/api/v1/items/" + blockedItemId).with(actor(VIEWER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(blockedItemId));
    }
}