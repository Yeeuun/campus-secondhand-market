package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m08admin.dto.OrderCancelRequest;
import com.campusmarket.m08admin.service.OrderAdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/orders")
public class OrderAdminController {
    private final OrderAdminService orders;

    public OrderAdminController(OrderAdminService orders) { this.orders = orders; }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderDecisionResponse> cancel(@PathVariable long id, @Valid @RequestBody OrderCancelRequest request) {
        return ApiResponse.ok(orders.cancel(id, request.reason()));
    }
}
