package com.campusmarket.m05message.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m05message.service.M05Exception;
import com.campusmarket.m01auth.service.M01Exception;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="com.campusmarket.m05message.controller")
public class MessageExceptionHandler {
    @ExceptionHandler(M05Exception.class) public ResponseEntity<ApiResponse<Void>> message(M05Exception e) { return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(),e.getMessage())); }
    @ExceptionHandler(M01Exception.class) public ResponseEntity<ApiResponse<Void>> auth(M01Exception e) { return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(),e.getMessage())); }
    @ExceptionHandler(DataAccessException.class) public ResponseEntity<ApiResponse<Void>> database() { return ResponseEntity.status(503).body(ApiResponse.error("DATABASE_UNAVAILABLE","消息数据服务暂不可用")); }
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalid() { return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_INPUT","请求参数不合法")); }
}
