package com.campusmarket.integration;

import com.campusmarket.CampusMarketApplication;
import com.campusmarket.common.BusinessException;
import com.campusmarket.common.security.ActorPort;
import com.campusmarket.demo.DemoController;
import com.campusmarket.m06review.service.OrderPort;
import com.campusmarket.m07report.service.ReportQueue;
import com.campusmarket.m07report.service.TargetPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** No fixture schema: integration must not query A/B/C's tables to start or authenticate. */
@SpringBootTest(classes=CampusMarketApplication.class,properties={
    "spring.datasource.url=jdbc:h2:mem:framework;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.sql.init.mode=never", "d.scheduler.enabled=false", "m04.order.enabled=false",
    "m01.verification-secret=integration-test-only-key-with-32-bytes-minimum"
})
@ActiveProfiles("integration") @AutoConfigureMockMvc
class FrameworkIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ApplicationContext context;
    @Autowired OrderPort orders;
    @Autowired TargetPort targets;
    @Autowired ReportQueue queue;

    @Test void sharedApplicationExposesHealthAndLoadsBothModules() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("OK"));
        assertNotNull(queue);
    }
    @Test void anonymousRequestUsesRealAuthentication() throws Exception {
        mvc.perform(get("/api/v1/reviews").param("itemId","10"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }
    @Test void missingOrderAndTargetServicesFailWithoutCrossModuleSql() {
        assertEquals("ORDER_ADAPTER_REQUIRED",assertThrows(BusinessException.class,()->orders.lock(1)).code);
        assertNotNull(targets);
    }
    @Test void demonstrationControllerIsAbsentInIntegration() {
        assertTrue(context.getBeansOfType(DemoController.class).isEmpty());
        assertEquals(1,context.getBeansOfType(ActorPort.class).size());
    }
}
