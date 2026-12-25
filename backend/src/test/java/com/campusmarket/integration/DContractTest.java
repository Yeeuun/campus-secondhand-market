package com.campusmarket.integration;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDateTime;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes=com.campusmarket.integration.m09fixture.M09TestConfiguration.class, properties={"spring.datasource.url=jdbc:h2:mem:m09isolated;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000","spring.sql.init.schema-locations=classpath:m09-schema.sql","m04.order.enabled=false"}) @AutoConfigureMockMvc @ActiveProfiles({"test","m09-isolated-test"})
class DContractTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    MockHttpSession actor(long id) {
        var s = new MockHttpSession(); s.setAttribute("userId", id); s.setAttribute("csrfToken", "test-token"); return s;
    }
    @BeforeEach void seed() {
        jdbc.update("UPDATE credit_maintenance SET paused=FALSE,last_review_id=0 WHERE id=1");
        jdbc.update("DELETE FROM credit_score_log"); jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM demo_credit_penalty"); jdbc.update("DELETE FROM demo_credit_admin");
        jdbc.update("DELETE FROM review"); jdbc.update("DELETE FROM report"); jdbc.update("DELETE FROM report_guard");
        jdbc.update("DELETE FROM demo_upload"); jdbc.update("DELETE FROM trade_order"); jdbc.update("DELETE FROM item"); jdbc.update("DELETE FROM `user`");
        for (long id=1; id<=4; id++) jdbc.update("INSERT INTO `user`(id,nickname,status) VALUES(?,?,'active')",id,"用户"+id);
        jdbc.update("INSERT INTO item(id,seller_id) VALUES(10,2)");
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,completed_at) VALUES(100,10,1,2,'completed',?)",LocalDateTime.now().minusDays(1));
    }
    @Test void anonymousCannotReadReviews() throws Exception {
        mvc.perform(get("/api/v1/reviews").param("itemId","10")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }
    @Test void writeRequiresCsrf() throws Exception {
        mvc.perform(post("/api/v1/reviews").session(actor(1)).contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}")).andExpect(status().isForbidden());
    }
    @Test void completedOrderAllowsOneReviewAndDerivesRecipient() throws Exception {
        var request="{\"orderId\":100,\"level\":\"medium\",\"content\":\"描述准确\",\"images\":[]}";
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content(request))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.toUserId").value(2)).andExpect(jsonPath("$.data.isAutoGood").value(false));
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content(request)).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/reviews").session(actor(2)).param("userId","2")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items[0].level").value("medium"));
    }
    @Test void outsiderCannotReview() throws Exception {
        mvc.perform(post("/api/v1/reviews").session(actor(3)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}")).andExpect(status().isForbidden());
    }
    @Test void reportDuplicateWithin24HoursReusesRecord() throws Exception {
        var req="{\"targetType\":\"item\",\"targetId\":10,\"reason\":\"false_information\",\"description\":\"与描述不符\"}";
        for(int i=0;i<2;i++) mvc.perform(post("/api/v1/reports").session(actor(1)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content(req)).andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("pending"));
        Assertions.assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM report",Integer.class));
    }
}
