package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m05message.service.M05Exception;
import com.campusmarket.m08admin.service.AdminApiException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = UserBanController.class)
public class UserBanExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalidInput() {
        return response(400, "INVALID_INPUT", "用户 ID 或封禁理由不合法");
    }

    @ExceptionHandler(AdminApiException.class)
    public ResponseEntity<ApiResponse<Void>> admin(AdminApiException exception) {
        return response(exception.status().value(), exception.code(), exception.getMessage());
    }

    @ExceptionHandler(M01Exception.class)
    public ResponseEntity<ApiResponse<Void>> account(M01Exception exception) {
        return response(exception.status(), exception.code(), exception.getMessage());
    }

    @ExceptionHandler(M05Exception.class)
    public ResponseEntity<ApiResponse<Void>> notice(M05Exception exception) {
        return response(exception.status(), exception.code(), exception.getMessage());
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> item(BizException exception) {
        return response(exception.getErrorCode().status().value(), exception.getErrorCode().name(), exception.getMessage());
    }

    private static ResponseEntity<ApiResponse<Void>> response(int status, String code, String message) {
        return ResponseEntity.status(status).body(ApiResponse.error(code, message));
    }
}
