package com.campusmarket.m08admin;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m06review.service.ReviewModerationService;
import com.campusmarket.m09credit.service.CreditService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:e-sprint2;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
    "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql,classpath:m08-category-test-schema.sql",
    "d.scheduler.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Sprint2ContentGovernanceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired CreditService credit;
    @Autowired ReviewModerationService reviews;

    @BeforeEach
    void setup() throws Exception {
        jdbc.execute("ALTER TABLE `user` ADD COLUMN IF NOT EXISTS credit_score INT NOT NULL DEFAULT 100");
        jdbc.execute("ALTER TABLE review ADD COLUMN IF NOT EXISTS is_hidden BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE review ADD COLUMN IF NOT EXISTS updated_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6)");
        String creditMigration = Files.readString(Path.of("../database/migrations/drafts/V010__m09_credit.sql"));
        String creditTable = creditMigration.substring(creditMigration.indexOf("CREATE TABLE credit_score_log"), creditMigration.indexOf(" ENGINE="));
        jdbc.execute(creditTable.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS "));
        var wanted = Files.readString(Path.of("../database/migrations/V014__m11_wanted_post.sql"));
        jdbc.execute(wanted.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ").replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM credit_score_log");
        jdbc.update("DELETE FROM review");
        jdbc.update("DELETE FROM wanted_post");
        jdbc.update("DELETE FROM `user`");
        jdbc.update("""
            INSERT INTO `user` (id, email, nickname, role, status, registered_at, updated_at)
            VALUES (81, 'admin@mail.szpu.edu.cn', 'Admin', 'admin', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                   (82, 'user@mail.szpu.edu.cn', 'User', 'user', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);
    }

    @Test
    void hidesReviewAndRecalculatesWithOneAudit() throws Exception {
        jdbc.update("""
            INSERT INTO review (id, order_id, item_id, from_user_id, to_user_id, level, content, images, created_at)
            VALUES (90, 3, 4, 81, 82, 'bad', 'malicious', '[]', CURRENT_TIMESTAMP)
            """);
        credit.reviewCreated(reviews.require(90));
        assertEquals(95, credit.summary(82).score());
        mvc.perform(get("/api/v1/admin/reviews/90").with(actor(81)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").value("malicious"));
        mvc.perform(put("/api/v1/admin/reviews/90/hide").with(actor(82)).with(csrf())
                .contentType("application/json").content("{\"reason\":\"checked\"}"))
                .andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put("/api/v1/admin/reviews/90/hide").with(actor(81)).with(csrf())
                    .contentType("application/json").content("{\"reason\":\"checked\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.score").value(100));
        }
        assertEquals(Boolean.TRUE, jdbc.queryForObject("SELECT is_hidden FROM review WHERE id=90", Boolean.class));
        assertAudit("REVIEW_HIDDEN", 90);
    }

    @Test
    void forcesWantedPostOffShelfAndAuditsOnlyOnce() throws Exception {
        jdbc.update("""
            INSERT INTO wanted_post(id, buyer_id, category_id, title, max_price, description)
            VALUES (45, 82, 1, 'wanted books', 10, 'checked listing')
            """);
        mvc.perform(get("/api/v1/admin/wanted-posts/45").with(actor(81)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("open"));
        mvc.perform(put("/api/v1/admin/wanted-posts/45/force-close").with(actor(81))
                .contentType("application/json").content("{\"reason\":\"checked\"}"))
                .andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put("/api/v1/admin/wanted-posts/45/force-close").with(actor(81)).with(csrf())
                    .contentType("application/json").content("{\"reason\":\"checked\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("off_shelf"));
        }
        assertAudit("WANTED_POST_FORCE_CLOSED", 45);
    }

    private void assertAudit(String action, long target) {
        assertEquals(List.of(81L), jdbc.queryForList(
                "SELECT actor_id FROM audit_log WHERE action = ? AND target_id = ?", Long.class, action, target));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor actor(long id) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new CurrentUserService.Principal(id), null, List.of()));
    }
}
