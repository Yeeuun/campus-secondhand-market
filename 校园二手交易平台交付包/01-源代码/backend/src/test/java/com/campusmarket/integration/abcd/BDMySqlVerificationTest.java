package com.campusmarket.integration.abcd;

import com.campusmarket.CampusMarketApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Explicit local MySQL verification; inherited transactional fixtures roll back after each case. */
@EnabledIfEnvironmentVariable(named="BD_MYSQL_VERIFY",matches="true")
@SpringBootTest(classes=CampusMarketApplication.class,properties={
    "spring.datasource.url=jdbc:mysql://127.0.0.1:33079/campus_market?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
    "spring.datasource.username=root", "spring.datasource.password=",
    "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
    "spring.sql.init.mode=never", "m04.order.enabled=true",
    "m04.order.auto-complete.initial-delay-ms=3600000", "d.scheduler.enabled=false",
    "campusmarket.upload-dir=./target/bd-mysql-uploads"
})
@ActiveProfiles("test") @AutoConfigureMockMvc
class BDMySqlVerificationTest extends ABCDIntegrationTest {
    @Test void submitTextReviewOnMySql() throws Exception {
        mvc.perform(post("/api/v1/reviews").with(actor(1)).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json").content("{\"orderId\":100,\"level\":\"medium\",\"content\":\"本机MySQL评价验收\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.level").value("medium"));
        mvc.perform(get("/api/v1/items/10").with(actor(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewsAvailable").value(true))
                .andExpect(jsonPath("$.data.reviews[0].reviewerNickname").value("同学1"))
                .andExpect(jsonPath("$.data.reviews[0].level").value("medium"))
                .andExpect(jsonPath("$.data.reviews[0].content").value("本机MySQL评价验收"))
                .andExpect(jsonPath("$.data.reviews[0].createdAt").isNotEmpty());
    }
    @Test void emptyItemReviewSectionIsAvailable() throws Exception {
        mvc.perform(get("/api/v1/items/10").with(actor(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewsAvailable").value(true))
                .andExpect(jsonPath("$.data.reviews").isEmpty());
    }
    @Test void reportAllThreeExistingTargetTypes() throws Exception {
        for (String[] target:new String[][]{{"item","10"},{"user","2"},{"order","100"}}) {
            mvc.perform(post("/api/v1/reports").with(actor(1)).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                    .contentType("application/json").content("{\"targetType\":\""+target[0]+"\",\"targetId\":"+target[1]+",\"reason\":\"other\",\"description\":\"MySQL三类目标验收\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.targetType").value(target[0]));
        }
    }
}
