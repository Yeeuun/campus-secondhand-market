package com.campusmarket.m07report.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.support.ActorPort;
import com.campusmarket.m07report.dto.ReportInput;
import com.campusmarket.m07report.entity.Report;
import com.campusmarket.m07report.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final ActorPort actors;
    private final ReportService reports;
    public ReportController(ActorPort actors, ReportService reports) { this.actors=actors; this.reports=reports; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Report> submit(@RequestBody ReportInput input, HttpServletRequest request) {
        return ApiResponse.ok(reports.submit(actors.requireUser(request), input));
    }
}
