package com.campusmarket.m04order.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.dto.CreateOrderResponse;
import com.campusmarket.m04order.dto.OrderListResponse;
import com.campusmarket.m04order.dto.OrderDecisionResponse;
import com.campusmarket.m04order.service.OrderApplicationService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderApplicationService orders;

    public OrderController(OrderApplicationService orders) {
        this.orders = orders;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CreateOrderResponse>> create(@Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(orders.create(request)));
    }

    @PutMapping("/{id}/accept")
    public ApiResponse<OrderDecisionResponse> accept(@PathVariable long id) {
        return ApiResponse.ok(orders.accept(id));
    }

    @PutMapping("/{id}/reject")
    public ApiResponse<OrderDecisionResponse> reject(@PathVariable long id) {
        return ApiResponse.ok(orders.reject(id));
    }
    @PutMapping("/{id}/cancel")
    public ApiResponse<OrderDecisionResponse> cancel(@PathVariable long id) {
        return ApiResponse.ok(orders.cancel(id));
    }

    @PutMapping("/{id}/complete")
    public ApiResponse<OrderDecisionResponse> complete(@PathVariable long id) {
        return ApiResponse.ok(orders.complete(id));
    }
    @GetMapping("/{id}")
    public ApiResponse<com.campusmarket.m04order.dto.OrderDetail> detail(@PathVariable long id) {
        return ApiResponse.ok(orders.detail(id));
    }

    @GetMapping
    public ApiResponse<OrderListResponse> list(@RequestParam(defaultValue = "buyer") String role,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.ok(orders.list(role, page, pageSize));
    }
}
