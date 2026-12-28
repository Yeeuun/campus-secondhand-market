package com.campusmarket.m13block.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.M01Exception;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="com.campusmarket.m13block.controller")
public class BlockExceptionHandler {
    @ExceptionHandler(M01Exception.class) public ResponseEntity<ApiResponse<Void>> auth(M01Exception e) { return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(),e.getMessage())); }
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalid() { return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_INPUT","请求参数不合法")); }
}
