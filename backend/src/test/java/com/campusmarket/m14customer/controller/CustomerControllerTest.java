package com.campusmarket.m14customer.controller;

import com.campusmarket.m14customer.dto.CustomerDtos.*;
import com.campusmarket.m14customer.service.CustomerService;
import com.campusmarket.m14customer.service.M14Exception;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerControllerTest {
    CustomerService service = mock(CustomerService.class);
    MockMvc mvc = MockMvcBuilders.standaloneSetup(new CustomerController(service))
            .setControllerAdvice(new M14ExceptionHandler()).build();

    @Test void routesAndEnvelope() throws Exception {
        when(service.ask(any())).thenReturn(new Answer(10L,"回答",List.of(),"免责",false,false,null));
        when(service.status(20L)).thenReturn(new Status(true,"AVAILABLE",true,false));
        mvc.perform(post("/api/v1/ai/customer-service").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":10,\"question\":\"问题\",\"conversationId\":20}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.itemId").value(10));
        mvc.perform(get("/api/v1/ai/customer-service/status").param("conversationId","20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.summaryEligible").value(true));
    }

    @Test void errorsUseModuleEnvelope() throws Exception {
        when(service.summarize(any())).thenThrow(M14Exception.forbidden());
        mvc.perform(post("/api/v1/ai/session-summary").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":20}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/v1/ai/customer-service").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(get("/api/v1/ai/customer-service/status").param("conversationId","abc"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }
}
