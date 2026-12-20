package com.campusmarket.m14customer.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m14customer.dto.CustomerDtos.*;
import com.campusmarket.m14customer.service.CustomerService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai")
public class CustomerController {
    private final CustomerService service;
    public CustomerController(CustomerService service) { this.service = service; }

    @PostMapping("/customer-service")
    public ApiResponse<Answer> ask(@RequestBody Question request) { return ApiResponse.ok(service.ask(request)); }

    @PostMapping("/session-summary")
    public ApiResponse<Summary> summary(@RequestBody SummaryRequest request) { return ApiResponse.ok(service.summarize(request)); }

    @GetMapping("/customer-service/status")
    public ApiResponse<Status> status(@RequestParam(required = false) Long conversationId) {
        return ApiResponse.ok(service.status(conversationId));
    }
}
