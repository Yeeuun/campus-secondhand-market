package com.campusmarket.integration.abcd;

import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m01auth.controller.UploadController;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderItemPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/** demo must not reintroduce a second upload controller or C order adapter. */
@SpringBootTest(classes=CampusMarketApplication.class,properties={
    "spring.datasource.url=jdbc:h2:mem:abcd-demo-startup;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "m04.order.enabled=true", "m04.order.auto-complete.initial-delay-ms=3600000"
})
@ActiveProfiles({"test","demo"})
class DemoProfileStartupTest {
    @Autowired ApplicationContext context;
    @Test void demoStartsWithTheSameAUploadControllerAndCOrderAdapter() {
        assertEquals(1,context.getBeansOfType(UploadController.class).size());
        assertEquals(1,context.getBeansOfType(OrderItemPort.class).size());
        assertNotNull(context.getBean(OrderApplicationService.class));
        assertTrue(context.getBeansOfType(com.campusmarket.m06review.service.ReviewScheduler.class).isEmpty());
    }
}
