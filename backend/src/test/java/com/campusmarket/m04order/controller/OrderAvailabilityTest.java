package com.campusmarket.m04order.controller;

import com.campusmarket.m04order.service.OrderApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderAvailabilityTest {
    @Test void disabledDecisionsReturnUnavailable() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new OrderUnavailableController()).build();
        for (var action : new String[]{"accept", "reject", "cancel", "complete"}) {
            mvc.perform(put("/api/v1/orders/1/" + action))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("ORDER_UNAVAILABLE"));
        }
    }

    @Test void enabledDecisionsDelegate() throws Exception {
        var service = mock(OrderApplicationService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new OrderController(service)).build();
        for (var action : new String[]{"accept", "reject", "cancel", "complete"}) {
            mvc.perform(put("/api/v1/orders/1/" + action)).andExpect(status().isOk());
        }
        verify(service).accept(1); verify(service).reject(1);
        verify(service).cancel(1); verify(service).complete(1);
    }
}
