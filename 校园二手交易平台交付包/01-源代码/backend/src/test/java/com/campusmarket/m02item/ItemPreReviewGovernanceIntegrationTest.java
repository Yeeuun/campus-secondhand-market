package com.campusmarket.m02item;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m02item.dto.ItemSaveRequest;
import com.campusmarket.m02item.dto.ItemSaveResult;
import com.campusmarket.m02item.service.ItemService;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.BooleanSupplier;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商品发布/编辑送审联调验收：后台预审队列能收到记录，且只展示每件商品的最新版本；
 * 后台商品审核列表展示编辑后的最新标题与描述。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:b-prereview;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql,classpath:m08-category-test-schema.sql",
        "d.scheduler.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ItemPreReviewGovernanceIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ItemService itemService;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Autowired
    MockMvc mvc;

    private TransactionTemplate transactions;

    @BeforeEach
    void setup() {
        transactions = new TransactionTemplate(transactionManager);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS ai_audit_record (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    target_type VARCHAR(16) NOT NULL,
                    target_id BIGINT NOT NULL,
                    source_key VARCHAR(80) NOT NULL,
                    risk_level VARCHAR(8),
                    risk_points VARCHAR(255),
                    summary VARCHAR(500),
                    suggestion VARCHAR(40),
                    status VARCHAR(12) NOT NULL,
                    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    reviewed_by BIGINT,
                    review_decision VARCHAR(24),
                    risk_delivery_due_at TIMESTAMP(6),
                    UNIQUE (target_type, target_id, source_key)
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS keyword_subscription (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    keyword VARCHAR(30) NOT NULL,
                    category_id BIGINT NULL,
                    max_price DECIMAL(10, 2) NULL,
                    enabled TINYINT(1) NOT NULL DEFAULT 1,
                    created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6)
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS user_notification (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    user_id BIGINT NOT NULL,
                    type VARCHAR(32) NOT NULL,
                    title VARCHAR(120) NOT NULL,
                    content VARCHAR(500) NOT NULL,
                    ref_type VARCHAR(32) NOT NULL,
                    ref_id BIGINT NOT NULL,
                    is_read TINYINT(1) NOT NULL DEFAULT 0,
                    created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    updated_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
                    UNIQUE (user_id, type, ref_id)
                )
                """);
        jdbc.update("DELETE FROM ai_audit_record");
        jdbc.update("DELETE FROM item_image");
        jdbc.update("DELETE FROM item");
        jdbc.update("DELETE FROM keyword_subscription");
        jdbc.update("DELETE FROM user_notification");
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM `user`");
        jdbc.update("""
                INSERT INTO `user` (id, email, nickname, role, status, registered_at, updated_at)
                VALUES (81, 'admin@mail.szpu.edu.cn', 'Admin', 'admin', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                       (82, 'seller@mail.szpu.edu.cn', 'Seller', 'user', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);
    }

    @Test
    @DisplayName("发布与编辑商品后后台均收到预审，队列只显示最新版本并展示最新商品内容")
    void publishAndEditSubmitPreReviewAndAdminShowsLatestVersion() throws Exception {
        ItemSaveRequest publish = new ItemSaveRequest("九成新 高数教材", 1L, new BigDecimal("25.00"), 2,
                "发布描述：图书馆门口面交", List.of("/uploads/202612/book.jpg"));
        ItemSaveResult created = transactions.execute(status -> itemService.publishWithKeywords(publish, 82L, List.of()));
        long itemId = created.id();

        await(() -> auditCount(itemId) == 1);
        long firstAuditId = jdbc.queryForObject(
                "SELECT id FROM ai_audit_record WHERE target_type = 'item' AND target_id = ?", Long.class, itemId);
        mvc.perform(get("/api/v1/admin/items/audit").with(admin(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(itemId))
                .andExpect(jsonPath("$.data[0].title").value("九成新 高数教材"))
                .andExpect(jsonPath("$.data[0].detail").value("发布描述：图书馆门口面交"))
                .andExpect(jsonPath("$.data[0].auditStatus").value("pending"));
        mvc.perform(get("/api/v1/admin/ai-audits").with(admin(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(firstAuditId))
                .andExpect(jsonPath("$.data[0].targetType").value("item"))
                .andExpect(jsonPath("$.data[0].targetId").value(itemId));

        ItemSaveRequest edit = new ItemSaveRequest("九成新 高数教材（降价）", 1L, new BigDecimal("22.00"), 2,
                "编辑后最新描述：已降价，可面交", List.of("/uploads/202612/book.jpg"));
        transactions.executeWithoutResult(status -> itemService.update(itemId, edit, 82L));

        await(() -> auditCount(itemId) == 2);
        long latestAuditId = jdbc.queryForObject(
                "SELECT id FROM ai_audit_record WHERE target_type = 'item' AND target_id = ? ORDER BY id DESC LIMIT 1",
                Long.class, itemId);
        assertTrue(latestAuditId > firstAuditId);
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(DISTINCT source_key) FROM ai_audit_record WHERE target_type = 'item' AND target_id = ?",
                Integer.class, itemId));

        // 后台商品列表显示编辑后的最新版本
        mvc.perform(get("/api/v1/admin/items/audit").with(admin(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(itemId))
                .andExpect(jsonPath("$.data[0].title").value("九成新 高数教材（降价）"))
                .andExpect(jsonPath("$.data[0].detail").value("编辑后最新描述：已降价，可面交"))
                .andExpect(jsonPath("$.data[0].auditStatus").value("pending"));
        // 后台预审队列只显示该商品最新一条版本记录
        mvc.perform(get("/api/v1/admin/ai-audits").with(admin(81)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(latestAuditId))
                .andExpect(jsonPath("$.data[0].targetType").value("item"))
                .andExpect(jsonPath("$.data[0].targetId").value(itemId));
    }

    private int auditCount(long itemId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_audit_record WHERE target_type = 'item' AND target_id = ?",
                Integer.class, itemId);
        return count == null ? 0 : count;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(condition.getAsBoolean(), "等待异步预审记录超时");
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentUserService.Principal(id), null, List.of()));
    }
}