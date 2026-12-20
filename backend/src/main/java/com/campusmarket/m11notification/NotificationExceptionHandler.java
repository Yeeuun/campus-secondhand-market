package com.campusmarket.m11notification;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.M01Exception;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = NotificationController.class)
public class NotificationExceptionHandler {
    @ExceptionHandler(NotificationException.class)
    public ResponseEntity<ApiResponse<Void>> notification(NotificationException e) {
        return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(), e.getMessage()));
    }
    @ExceptionHandler(M01Exception.class)
    public ResponseEntity<ApiResponse<Void>> auth(M01Exception e) {
        return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(), e.getMessage()));
    }
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> invalid() {
        return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_INPUT", "请求参数不合法"));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiResponse<Void>> database() {
        return ResponseEntity.status(503).body(ApiResponse.error("DATABASE_UNAVAILABLE", "通知数据服务暂不可用"));
    }
}
