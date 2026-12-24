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
import org.springframework.boot.test.mock.mockito.SpyBean;
import com.campusmarket.m09credit.service.CreditAccountPort;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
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
    "d.scheduler.enabled=false",
    "m04.order.enabled=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Sprint2ContentGovernanceTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired CreditService credit;
    @Autowired ReviewModerationService reviews;
    @SpyBean CreditAccountPort accounts;
    @Autowired CreditGovernancePort governance;

    @BeforeEach
    void setup() throws Exception {
        reset(accounts);
        jdbc.execute("ALTER TABLE `user` ADD COLUMN IF NOT EXISTS credit_score INT NOT NULL DEFAULT 100");
        jdbc.execute("ALTER TABLE review ADD COLUMN IF NOT EXISTS is_hidden BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE review ADD COLUMN IF NOT EXISTS updated_at DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6)");
        String creditMigration = Files.readString(Path.of("../database/migrations/drafts/V010__m09_credit.sql"));
        String creditTable = creditMigration.substring(creditMigration.indexOf("CREATE TABLE credit_score_log"), creditMigration.indexOf(" ENGINE="));
        jdbc.execute(creditTable.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ")
                .replace("'review','auto_review','no_show','violation','hidden_recalculation'",
                        "'review','no_show_penalty','violation_penalty','review_hidden_recalc'"));
        var wanted = Files.readString(Path.of("../database/migrations/V014__m11_wanted_post.sql"));
        jdbc.execute(wanted.replace("CREATE TABLE ", "CREATE TABLE IF NOT EXISTS ").replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ""));
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM credit_score_log");
        jdbc.update("DELETE FROM review");
        jdbc.update("DELETE FROM report");
        jdbc.update("DELETE FROM trade_order");
        jdbc.update("DELETE FROM item");
        jdbc.update("DELETE FROM wanted_post");
        jdbc.update("DELETE FROM `user`");
        jdbc.update("""
            INSERT INTO `user` (id, email, nickname, role, status, registered_at, updated_at)
            VALUES (81, 'admin@mail.szpu.edu.cn', 'Admin', 'admin', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                   (82, 'user@mail.szpu.edu.cn', 'User', 'user', 'active', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);
    }

    @ParameterizedTest
    @CsvSource({"no_show,10,no_show_penalty", "false_information,10,violation_penalty",
            "offsite_fraud,20,violation_penalty", "prohibited_item,10,violation_penalty",
            "harassment,10,violation_penalty", "trade_dispute,10,violation_penalty", "other,10,violation_penalty"})
    void upheldReportUsesFixedCategoryRuleAndDoesNotDeductTwice(String category, int deduction, String reasonType) throws Exception {
        seedReport(category);
        decide("uphold", "force_off_shelf_item").andExpect(status().isOk());
        assertEquals(100 - deduction, credit.summary(82).score());
        assertEquals(reasonType, credit.logs(82, 1, 10).items().get(0).reasonType());
        credit.applyReportPenalty(91);
        decide("uphold", "force_off_shelf_item").andExpect(status().isConflict());
        assertEquals(1, credit.logs(82, 1, 10).total());
        assertAudit("REPORT_UPHELD", 91);
    }

    @Test
    void rejectedReportDoesNotChangeScoreOrWriteCreditLog() throws Exception {
        seedReport("offsite_fraud");
        decide("reject", "none").andExpect(status().isOk());
        assertEquals(100, credit.summary(82).score());
        assertEquals(0, credit.logs(82, 1, 10).total());
        assertEquals("on_sale", jdbc.queryForObject("SELECT status FROM item WHERE id=92", String.class));
    }

    @Test
    void creditWriteFailureRollsBackReportDispositionAndAudit() throws Exception {
        seedReport("offsite_fraud");
        doThrow(new IllegalStateException("credit write failed")).when(accounts).saveScore(anyLong(), anyInt());
        decide("uphold", "force_off_shelf_item").andExpect(status().is5xxServerError());
        assertEquals("pending", jdbc.queryForObject("SELECT status FROM report WHERE id=91", String.class));
        assertEquals("on_sale", jdbc.queryForObject("SELECT status FROM item WHERE id=92", String.class));
        assertEquals(100, credit.summary(82).score());
        assertEquals(0, credit.logs(82, 1, 10).total());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Integer.class));
    }

    @Test
    void penaltyClampsAndAllHistoricalDeltasStillSumToBalance() throws Exception {
        seedReport("offsite_fraud");
        // Produce the starting balance through real events so the ledger remains consistent.
        for (int i = 0; i < 19; i++) credit.reviewCreated(new com.campusmarket.m06review.entity.Review(
                1000 + i, 1000 + i, 92, 81, 82, "bad", "", List.of(), false, java.time.LocalDateTime.now()));
        decide("uphold", "force_off_shelf_item").andExpect(status().isOk());
        var entry = credit.logs(82, 1, 10).items().get(0);
        assertEquals(-5, entry.delta()); assertEquals(0, entry.balance()); assertEquals(-20, entry.requestedDelta());
        assertEquals(credit.summary(82).score(), 100 + jdbc.queryForObject(
                "SELECT SUM(delta) FROM credit_score_log WHERE user_id=82", Integer.class));
    }

    @Test
    void orderPenaltyTargetsOtherParticipantAndUserPenaltyTargetsReportedUser() {
        seedReport("no_show");
        jdbc.update("""
            INSERT INTO trade_order(id,item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,
                buyer_id,seller_id,status,appoint_time,appoint_place)
            VALUES(93,92,'book',10,'/cover.jpg',81,82,'cancelled',CURRENT_TIMESTAMP,'campus')
            """);
        jdbc.update("UPDATE report SET target_type='order',target_id=93,status='processed' WHERE id=91");
        new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource()))
                .execute(status -> { assertEquals(82, governance.lockConfirmedPenalty(91).userId()); return null; });
        credit.applyReportPenalty(91);
        jdbc.update("INSERT INTO report(id,reporter_id,target_type,target_id,reason,status,created_at,updated_at) VALUES(94,81,'user',82,'offsite_fraud','processed',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        credit.applyReportPenalty(94);
        assertEquals(70, credit.summary(82).score()); assertEquals(100, credit.summary(81).score());
    }

    private void seedReport(String category) {
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,audit_status) VALUES(92,82,1,'book',10,9,'approved')");
        jdbc.update("INSERT INTO report(id,reporter_id,target_type,target_id,reason,status,created_at,updated_at) VALUES(91,81,'item',92,?,'pending',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)", category);
    }

    private org.springframework.test.web.servlet.ResultActions decide(String decision, String action) throws Exception {
        return mvc.perform(post("/api/v1/admin/reports/91/decision").with(actor(81)).with(csrf())
                .contentType("application/json").content("{\"decision\":\"" + decision + "\",\"action\":\"" + action + "\",\"reason\":\"checked\"}"));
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
