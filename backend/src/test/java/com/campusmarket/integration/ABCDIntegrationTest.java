package com.campusmarket.integration;

import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UploadRecords;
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
    "m02.upload-dir=./target/abcd-uploads", "d.scheduler.enabled=false"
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
                .andExpect(jsonPath("$.data.reviews[0].reviewerNickname").value("同学1"));
        mvc.perform(get("/api/v1/users/2/profile").with(actor(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reviews.status").value("AVAILABLE"));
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
    @Test void conversationOrderAcceptanceCompletionAndReview() throws Exception {
        String request=json.writeValueAsString(java.util.Map.of("itemId",10,"appointTime",LocalDateTime.now().plusDays(1),"appointPlace","图书馆"));
        mvc.perform(post("/api/v1/orders").with(actor(1)).with(csrf()).contentType("application/json").content(request))
                .andExpect(status().isConflict());
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(10,1,2,'教材',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        var result=mvc.perform(post("/api/v1/orders").with(actor(1)).with(csrf()).contentType("application/json").content(request))
                .andExpect(status().isCreated()).andReturn();
        long id=json.readTree(result.getResponse().getContentAsString()).path("data").path("orderId").asLong();
        mvc.perform(put("/api/v1/orders/"+id+"/accept").with(actor(2)).with(csrf())).andExpect(status().isOk());
        assertEquals("sold",jdbc.queryForObject("SELECT status FROM item WHERE id=10",String.class));
        mvc.perform(put("/api/v1/orders/"+id+"/complete").with(actor(1)).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/v1/orders/"+id+"/complete").with(actor(2)).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/reviews").with(actor(1)).with(csrf()).contentType("application/json")
                .content("{\"orderId\":"+id+",\"level\":\"good\"}")).andExpect(status().isCreated());
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE msg_type='system_notice'",Long.class)>0);
    }
}
