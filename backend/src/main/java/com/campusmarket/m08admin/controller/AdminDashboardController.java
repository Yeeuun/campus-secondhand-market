package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.dto.AdminItemReviewRequest;
import com.campusmarket.m08admin.dto.AdminItemView;
import com.campusmarket.m08admin.dto.AdminReportDecisionRequest;
import com.campusmarket.m08admin.dto.AdminReportView;
import com.campusmarket.m08admin.dto.AdminReportDetail;
import com.campusmarket.m08admin.dto.AdminSummary;
import com.campusmarket.m08admin.service.AdminDashboardService;
import com.campusmarket.m08admin.service.ReportDecisionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminDashboardController {
    private final AdminDashboardService dashboard;
    private final ReportDecisionService decisions;

    public AdminDashboardController(AdminDashboardService dashboard, ReportDecisionService decisions) {
        this.dashboard = dashboard;
        this.decisions = decisions;
    }

    @GetMapping("/summary")
    public ApiResponse<AdminSummary> summary() { return ApiResponse.ok(dashboard.summary()); }

    @GetMapping("/items/audit")
    public ApiResponse<List<AdminItemView>> items() { return ApiResponse.ok(dashboard.listItems()); }

    @PostMapping("/items/{id}/audit")
    public ApiResponse<AdminItemView> review(@PathVariable long id, @Valid @RequestBody AdminItemReviewRequest request) {
        return ApiResponse.ok(dashboard.reviewItem(id, request.decision(), request.reason()));
    }

    @GetMapping("/reports")
    public ApiResponse<List<AdminReportView>> reports() { return ApiResponse.ok(dashboard.listReports()); }

    @GetMapping("/reports/{id}")
    public ApiResponse<AdminReportDetail> reportDetail(@PathVariable long id) {
        return ApiResponse.ok(dashboard.reportDetail(id));
    }

    @PostMapping("/reports/{id}/decision")
    public ApiResponse<AdminReportView> decide(@PathVariable long id,
                                                @Valid @RequestBody AdminReportDecisionRequest request) {
        return ApiResponse.ok(decisions.resolve(id, request.decision(), request.action(), request.reason()));
    }
}
