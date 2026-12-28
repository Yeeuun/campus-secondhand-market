package com.campusmarket.m14customer.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m14customer.service.M14Exception;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@RestControllerAdvice(assignableTypes = CustomerController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class M14ExceptionHandler {
    @ExceptionHandler(M14Exception.class)
    public ResponseEntity<ApiResponse<Void>> handle(M14Exception e) {
        return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(), e.getMessage()));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalid(Exception e) {
        return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_INPUT", "请求参数不合法"));
    }
}
