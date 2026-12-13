package com.campusmarket.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes=com.campusmarket.CampusMarketApplication.class,properties={"spring.datasource.url=jdbc:h2:mem:demoorders;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1","d.scheduler.enabled=false"})
@ActiveProfiles("demo") @AutoConfigureMockMvc
class DemoOrdersTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Test void newDemoOrderCanBeReviewedWithoutRemovingPastReviews() throws Exception {
        var s=new MockHttpSession();s.setAttribute("userId",1L);s.setAttribute("csrfToken","token");
        mvc.perform(post("/demo/orders").session(s)).andExpect(status().isForbidden());
        long first=create(s);
        mvc.perform(get("/api/v1/reviews/eligibility").session(s).param("orderId",""+first)).andExpect(jsonPath("$.data.canReview").value(true));
        mvc.perform(post("/api/v1/reviews").session(s).header("X-CSRF-TOKEN","token").contentType("application/json").content("{\"orderId\":"+first+",\"level\":\"good\"}")).andExpect(status().isCreated());
        long second=create(s);assertNotEquals(first,second);
        mvc.perform(get("/api/v1/reviews/eligibility").session(s).param("orderId",""+first)).andExpect(jsonPath("$.data.reason").value("REVIEW_EXISTS"));
        mvc.perform(get("/api/v1/reviews/eligibility").session(s).param("orderId",""+second)).andExpect(jsonPath("$.data.canReview").value(true));
        mvc.perform(get("/demo/orders").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].orderId").value(second)).andExpect(jsonPath("$.data[0].canReview").value(true));
        s.setAttribute("userId",3L);
        mvc.perform(post("/demo/orders").session(s).header("X-CSRF-TOKEN","token")).andExpect(status().isForbidden());
    }
    private long create(MockHttpSession s) throws Exception {
        var result=mvc.perform(post("/demo/orders").session(s).header("X-CSRF-TOKEN","token")).andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("orderId").asLong();
    }
}
