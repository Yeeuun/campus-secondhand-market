package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m08admin.service.AdminApiException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = OrderAdminController.class)
public class OrderAdminExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalidInput(Exception exception) {
        return response(HttpStatus.BAD_REQUEST.value(), "INVALID_INPUT", "订单 ID 或取消理由不合法");
    }

    @ExceptionHandler(OrderApplicationService.OrderNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> notFound() {
        return response(404, "ORDER_NOT_FOUND", "订单不存在");
    }

    @ExceptionHandler(OrderApplicationService.OrderConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict() {
        return response(409, "ORDER_STATE_CONFLICT", "订单或商品状态已变化，请刷新后重试");
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> itemFailure(BizException exception) {
        String code = exception.getErrorCode() == ErrorCode.ITEM_STATE_CONFLICT
                ? "ORDER_STATE_CONFLICT" : exception.getErrorCode().name();
        return response(exception.getErrorCode().status().value(), code, exception.getMessage());
    }

    @ExceptionHandler(AdminApiException.class)
    public ResponseEntity<ApiResponse<Void>> unavailable(AdminApiException exception) {
        return response(exception.status().value(), exception.code(), exception.getMessage());
    }

    @ExceptionHandler(M01Exception.class)
    public ResponseEntity<ApiResponse<Void>> identity(M01Exception exception) {
        return response(exception.status(), exception.code(), exception.getMessage());
    }

    private static ResponseEntity<ApiResponse<Void>> response(int status, String code, String message) {
        return ResponseEntity.status(status).body(ApiResponse.error(code, message));
    }
}
