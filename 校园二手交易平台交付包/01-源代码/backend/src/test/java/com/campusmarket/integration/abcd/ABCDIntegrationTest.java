package com.campusmarket.integration.abcd;

import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.integration.abcd.UploadRecords;
import com.campusmarket.m06review.service.ReviewService;
import com.campusmarket.m06review.service.OrderPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real A/B/C/D services, isolated in-memory database, with production authentication and CSRF filters. */
@SpringBootTest(classes=CampusMarketApplication.class, properties={
    "spring.datasource.url=jdbc:h2:mem:abcd;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1",
    "m04.order.enabled=true", "m04.order.auto-complete.initial-delay-ms=3600000",
    "campusmarket.upload-dir=./target/abcd-uploads", "d.scheduler.enabled=false",
    "spring.sql.init.schema-locations=file:src/test/java/com/campusmarket/integration/abcd/fixtures/abcd-schema.sql"
})
@AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class ABCDIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UploadRecords uploads;
    @Autowired ReviewService reviews;
    @Autowired OrderPort orders;
    RequestPostProcessor actor(long id) {
        return authentication(new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(id),"",List.of()));
    }
    @BeforeEach void seed() {
        for(long id=1;id<=3;id++) jdbc.update("INSERT INTO `user`(id,email,nickname,role,status,registered_at,updated_at) VALUES(?,?,?,'user','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",id,"u"+id+"@mail.szpu.edu.cn","同学"+id);
        jdbc.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,status,audit_status) VALUES(10,2,1,'教材',20,2,'on_sale','approved')");
        jdbc.update("INSERT INTO item_image(item_id,url,is_cover,sort_no) VALUES(10,'/uploads/202612/book.png',1,0)");
        jdbc.update("INSERT INTO trade_order(id,item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,completed_at) VALUES(100,10,'教材',20,'/uploads/202612/book.png',1,2,'completed',?,'图书馆',?)",LocalDateTime.now().minusDays(2),LocalDateTime.now().minusDays(1));
    }
    @Test void sharedUploadReviewAndBothDisplayAdapters() throws Exception {
        byte[] png=java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        var result=mvc.perform(multipart("/api/v1/uploads").file(new MockMultipartFile("file","review.png","image/png",png)).param("usage","review").with(actor(1)).with(csrf()))
                .andExpect(status().isCreated()).andReturn();
        String url=json.readTree(result.getResponse().getContentAsString()).path("data").path("url").asText();
        assertTrue(url.matches("/uploads/\\d{6}/[a-z0-9]+\\.png"));
        mvc.perform(post("/api/v1/reviews").with(actor(1)).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(java.util.Map.of("orderId",100,"level","good","content","面交顺利","images",List.of(url)))))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/items/10").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reviewsAvailable").value(true))
                .andExpect(jsonPath("$.data.reviews[0].reviewerNickname").value("同学1"))
                .andExpect(jsonPath("$.data.reviews[0].images[0]").value(url));
        mvc.perform(get("/api/v1/users/2/profile").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reviews.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.reviews.items[0].images[0]").value(url))
                .andExpect(jsonPath("$.data.reviews.items[0].email").doesNotExist());
        long reviewId=jdbc.queryForObject("SELECT id FROM review WHERE order_id=100 AND from_user_id=1",Long.class);
        context.getBean(com.campusmarket.m06review.service.ReviewModerationService.class).hide(reviewId,LocalDateTime.now());
        mvc.perform(get("/api/v1/users/2/profile").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reviews.items").isEmpty());
        mvc.perform(get("/api/v1/reviews").with(actor(1)).param("itemId","10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/items/10").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reviews").isEmpty());
    }
    @Test void repeatedReportReturnsTheSameRecordWithDuplicateFlag() throws Exception {
        String body="{\"targetType\":\"item\",\"targetId\":10,\"reason\":\"other\"}";
        var first=mvc.perform(post("/api/v1/reports").with(actor(1)).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.duplicate").value(false)).andReturn();
        long id=json.readTree(first.getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(post("/api/v1/reports").with(actor(1)).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.duplicate").value(true))
                .andExpect(jsonPath("$.data.id").value(id));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM report",Integer.class));
    }
    @Test void foreignAndWrongUsageUploadsAreRejected() throws Exception {
        uploads.record(2,"review","/uploads/202612/foreign.png");
        uploads.record(1,"item","/uploads/202612/item.png");
        for(String file:List.of("foreign","item","missing")) {
            mvc.perform(post("/api/v1/reviews").with(actor(1)).with(csrf()).contentType("application/json")
                    .content("{\"orderId\":100,\"level\":\"good\",\"images\":[\"/uploads/202612/"+file+".png\"]}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
        }
    }
    @Test void reportTargetExistenceAndAllItemStates() throws Exception {
        mvc.perform(post("/api/v1/reports").with(actor(1)).with(csrf()).contentType("application/json")
                .content("{\"targetType\":\"item\",\"targetId\":999,\"reason\":\"false_information\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TARGET_NOT_FOUND"));
        for(String state:List.of("on_sale","sold","off_shelf")) {
            jdbc.update("UPDATE item SET status=? WHERE id=10",state);
            mvc.perform(post("/api/v1/reports").with(actor(1)).with(csrf()).contentType("application/json")
                    .content("{\"targetType\":\"item\",\"targetId\":10,\"reason\":\"false_information\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/v1/reports").with(actor(3)).with(csrf()).contentType("application/json")
                .content("{\"targetType\":\"order\",\"targetId\":100,\"reason\":\"trade_dispute\"}"))
                .andExpect(status().isForbidden());
    }
    @Test void automaticReviewsUseRealOrderFactsAndRenderDefaultText() throws Exception {
        jdbc.update("UPDATE trade_order SET completed_at=? WHERE id=100",LocalDateTime.now().minusDays(8));
        assertTrue(orders.overdueIds(LocalDateTime.now().minusDays(7),0,50).contains(100L));
        assertEquals(2,reviews.fillOverdue(100));
        assertEquals(0,reviews.fillOverdue(100));
        mvc.perform(get("/api/v1/items/10").with(actor(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviews[0].autoDefault").value(true));
    }
    @Test void csrfAndAuthenticationUseA() throws Exception {
        mvc.perform(get("/api/v1/reviews").param("itemId","10")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/reviews").with(actor(1)).contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }
    @Test void creditUsesRealSessionAndAccountAdapter() throws Exception {
        mvc.perform(post("/api/v1/reviews").with(actor(1)).with(csrf()).contentType("application/json")
                .content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/users/2/credit").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.score").value(102));
        mvc.perform(get("/api/v1/users/me/credit-logs").with(actor(2)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/v1/users/me/credit-logs").with(actor(1)).param("userId","2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/users/me/credit-logs")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/reviews").with(actor(1)).with(csrf()).contentType("application/json")
                .content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isConflict());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM credit_score_log",Integer.class));
        assertEquals(102,jdbc.queryForObject("SELECT credit_score FROM `user` WHERE id=2",Integer.class));
    }
    @Test void creditWarningBoundaryAndAuthentication() throws Exception {
        mvc.perform(get("/api/v1/users/2/credit")).andExpect(status().isUnauthorized());
        for(int score:List.of(59,60)) {
            jdbc.update("UPDATE `user` SET credit_score=? WHERE id=2",score);
            mvc.perform(get("/api/v1/users/2/credit").with(actor(1))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.score").value(score))
                    .andExpect(jsonPath("$.data.lowCredit").value(score<60));
        }
    }
    @Test void blockingPreservesCreditProfileHistoryAndReadOnlyState() throws Exception {
        var created=mvc.perform(post("/api/v1/conversations").with(actor(1)).with(csrf())
                .contentType("application/json").content("{\"itemId\":10}"))
                .andExpect(status().isOk()).andReturn();
        long thread=json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertTrue(thread>0);
        mvc.perform(post("/api/v1/blocks").with(actor(1)).with(csrf()).contentType("application/json")
                .content("{\"blockedId\":2}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/2/credit").with(actor(1))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/2/profile").with(actor(1))).andExpect(status().isOk());
        for(long id:List.of(1L,2L)) {
            mvc.perform(get("/api/v1/conversations/"+thread+"/messages").with(actor(id)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.conversation.readOnlyReason").value("USER_BLOCKED"));
            mvc.perform(post("/api/v1/conversations/"+thread+"/messages").with(actor(id)).with(csrf())
                    .contentType("application/json").content("{\"content\":\"你好\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USER_BLOCKED"));
        }
        mvc.perform(delete("/api/v1/blocks/2").with(actor(1)).with(csrf())).andExpect(status().isOk());
        jdbc.update("UPDATE item SET status='off_shelf' WHERE id=10");
        mvc.perform(get("/api/v1/conversations/"+thread+"/messages").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.conversation.readOnlyReason").value("ITEM_OFF_SHELF"));
    }
    @Autowired org.springframework.context.ApplicationContext context;
    @Test void usesOnlyTheExistingCAdapters() {
        assertEquals(1,context.getBeansOfType(com.campusmarket.m04order.service.OrderItemPort.class).size());
        assertEquals(1,context.getBeansOfType(com.campusmarket.m04order.service.OrderConversationPort.class).size());
        assertEquals(1,context.getBeansOfType(com.campusmarket.m02item.service.OrderClosePort.class).size());
        assertEquals(1,context.getBeansOfType(com.campusmarket.m02item.service.OrderQueryPort.class).size());
        assertEquals(1,context.getBeansOfType(com.campusmarket.m06review.service.CompletedOrderQueryPort.class).size());
        assertInstanceOf(ReviewUploadStorage.class, context.getBean(com.campusmarket.common.UploadStorage.class));
        assertInstanceOf(com.campusmarket.m04order.integration.M02OrderItemAdapter.class,
                context.getBean(com.campusmarket.m04order.service.OrderItemPort.class));
        assertNotNull(context.getBean(com.campusmarket.m04order.service.OrderApplicationService.class));
        assertEquals(1,context.getBeansOfType(com.campusmarket.m01auth.controller.UploadController.class).size());
        assertTrue(context.getBeansOfType(com.campusmarket.m06review.service.ReviewScheduler.class).isEmpty());
    }
}
