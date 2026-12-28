package com.campusmarket.integration;

import com.campusmarket.m09credit.service.CreditBackfillService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CreditBackfillMaintenanceTest extends DContractTest {
    @Autowired CreditBackfillService backfill;

    @Test void backfillRejectsOnlineReviewsAndAutomaticallyReopensAfterSuccessfulReconciliation() throws Exception {
        jdbc.update("INSERT INTO demo_credit_admin VALUES(4)");
        mvc.perform(post("/api/v1/admin/credit-backfill/start").session(actor(4)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token")
                .contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("CREDIT_BACKFILL_IN_PROGRESS"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM review", Integer.class));
        mvc.perform(post("/api/v1/admin/credit-backfill/page").session(actor(4)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.completed").value(true))
                .andExpect(jsonPath("$.data.checkedUsers").value(4));
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token")
                .contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isCreated());
    }

    @Test void reconciliationDetectsAUserWithoutAnyLedgerAndKeepsWritesPaused() throws Exception {
        jdbc.update("INSERT INTO demo_credit_admin VALUES(4)");
        jdbc.update("UPDATE `user` SET credit_score=99 WHERE id=2");
        mvc.perform(post("/api/v1/admin/credit-backfill/start").session(actor(4)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/credit-backfill/page").session(actor(4)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.completed").value(false))
                .andExpect(jsonPath("$.data.mismatches[0].userId").value(2));
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token")
                .contentType("application/json").content("{\"orderId\":100,\"level\":\"good\"}"))
                .andExpect(status().isServiceUnavailable());
        jdbc.update("UPDATE `user` SET credit_score=100 WHERE id=2");
        mvc.perform(post("/api/v1/admin/credit-backfill/page").session(actor(4)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.completed").value(true));
    }

    @Test void backfillEndpointsRequireAdministratorAndCsrf() throws Exception {
        mvc.perform(post("/api/v1/admin/credit-backfill/start").session(actor(1)).header("X-CSRF-TOKEN","test-token"))
                .andExpect(status().isForbidden());
        jdbc.update("INSERT INTO demo_credit_admin VALUES(4)");
        mvc.perform(post("/api/v1/admin/credit-backfill/start").session(actor(4)))
                .andExpect(status().isForbidden());
    }
}
