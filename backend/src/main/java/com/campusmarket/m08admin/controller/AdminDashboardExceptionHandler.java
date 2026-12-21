package com.campusmarket.m08admin.controller;

import com.campusmarket.m10audit.AiAuditAdminController;
import com.campusmarket.m09credit.controller.CreditController;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m04order.service.OrderApplicationService;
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
@RestControllerAdvice(assignableTypes = {AdminDashboardController.class, AiAuditAdminController.class, AdminWantedPostController.class, AdminReviewLookupController.class, CreditController.class})
public class AdminDashboardExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> invalidInput() {
        return response(400, "INVALID_INPUT", "请求参数不合法");
    }

    @ExceptionHandler(AdminApiException.class)
    public ResponseEntity<ApiResponse<Void>> admin(AdminApiException error) {
        return response(error.status().value(), error.code(), error.getMessage());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> report(BusinessException error) {
        return response(error.status, error.code, error.getMessage());
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> item(BizException error) {
        return response(error.getErrorCode().status().value(), error.getErrorCode().name(), error.getMessage());
    }

    @ExceptionHandler(OrderApplicationService.OrderNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> orderMissing() {
        return response(404, "ORDER_NOT_FOUND", "订单不存在");
    }

    @ExceptionHandler(OrderApplicationService.OrderConflictException.class)
    public ResponseEntity<ApiResponse<Void>> orderConflict() {
        return response(409, "ORDER_STATE_CONFLICT", "订单状态已变化，请刷新后重试");
    }

    @ExceptionHandler(M01Exception.class)
    public ResponseEntity<ApiResponse<Void>> account(M01Exception error) {
        return response(error.status(), error.code(), error.getMessage());
    }

    @ExceptionHandler(M05Exception.class)
    public ResponseEntity<ApiResponse<Void>> notice(M05Exception error) {
        return response(error.status(), error.code(), error.getMessage());
    }

    private static ResponseEntity<ApiResponse<Void>> response(int status, String code, String message) {
        return ResponseEntity.status(status).body(ApiResponse.error(code, message));
    }
}
