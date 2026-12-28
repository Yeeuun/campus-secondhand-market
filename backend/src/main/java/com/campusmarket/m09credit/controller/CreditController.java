package com.campusmarket.m09credit.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.integration.abcd.support.ActorPort;
import com.campusmarket.m09credit.dto.CreditSummary;
import com.campusmarket.m09credit.entity.CreditLog;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import com.campusmarket.m09credit.service.CreditService;
import com.campusmarket.m09credit.service.CreditBackfillService;
import com.campusmarket.m09credit.repository.JdbcCreditMaintenance;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CreditController {
    private final ActorPort actors;
    private final CreditGovernancePort governance;
    private final CreditService credit;
    private final CreditBackfillService backfill;
    public CreditController(ActorPort actors, CreditGovernancePort governance, CreditService credit,CreditBackfillService backfill) {
        this.actors = actors; this.governance = governance; this.credit = credit;
        this.backfill=backfill;
    }
    @GetMapping("/users/{id}/credit")
    public ApiResponse<CreditSummary> summary(@PathVariable long id) { return ApiResponse.ok(credit.summary(id)); }
    @GetMapping("/users/me/credit-logs")
    public ApiResponse<Page<CreditLog>> logs(@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int pageSize, HttpServletRequest request) {
        return ApiResponse.ok(credit.logs(actors.requireUser(request), page, pageSize));
    }
    public record HideInput(String reason) {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void rejectUnknown(String name, Object value) {
            throw com.campusmarket.integration.abcd.support.BusinessException.invalid("请求含未约定字段：" + name);
        }
    }
    @GetMapping("/admin/credit-backfill")
    public ApiResponse<JdbcCreditMaintenance.State> backfillState(HttpServletRequest request) {
        governance.requireAdmin(request);
        return ApiResponse.ok(backfill.state());
    }
    @PostMapping("/admin/credit-backfill/start")
    public ApiResponse<JdbcCreditMaintenance.State> startBackfill(HttpServletRequest request) {
        governance.requireAdmin(request);
        return ApiResponse.ok(backfill.start());
    }
    @PostMapping("/admin/credit-backfill/page")
    public ApiResponse<CreditBackfillService.Progress> runBackfillPage(HttpServletRequest request) {
        governance.requireAdmin(request);
        return ApiResponse.ok(backfill.runPage());
    }
    @PutMapping("/admin/reviews/{id}/hide")
    public ApiResponse<CreditSummary> hide(@PathVariable long id, @RequestBody HideInput input, HttpServletRequest request) {
        actors.requireUser(request);
        long admin = governance.requireAdmin(request);
        return ApiResponse.ok(credit.hideReview(admin, id, input.reason()));
    }
}
