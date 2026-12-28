package com.campusmarket.m04order.controller;

import com.campusmarket.common.ApiResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/** No order operation is available until real A/B adapters are integrated. */
@RestController
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "false", matchIfMissing = true)
@RequestMapping("/api/v1/orders")
public class OrderUnavailableController {
    @RequestMapping(method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<ApiResponse<Void>> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error("ORDER_UNAVAILABLE", "订单功能等待身份与商品服务接入"));
    }

    @RequestMapping(path = "/{id}", method = RequestMethod.GET)
    public ResponseEntity<ApiResponse<Void>> detailUnavailable(@PathVariable long id) {
        return unavailable();
    }

    @PutMapping("/{id}/{action:accept|reject|cancel|complete}")
    public ResponseEntity<ApiResponse<Void>> decisionUnavailable(@PathVariable long id) {
        return unavailable();
    }
}
