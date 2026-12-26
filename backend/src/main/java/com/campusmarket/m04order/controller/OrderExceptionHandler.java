package com.campusmarket.m04order.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m04order.service.OrderApplicationService;
import com.campusmarket.m04order.service.OrderParticipantRules;
import com.campusmarket.m02item.support.BizException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** M04-only HTTP mapping; shared exception handling remains unchanged. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = OrderController.class)
public class OrderExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResponse<Void>> invalidInput(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "订单参数不合法");
    }

    @ExceptionHandler(OrderParticipantRules.MissingIdentityException.class)
    public ResponseEntity<ApiResponse<Void>> unauthenticated() {
        return response(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "请先登录");
    }

    @ExceptionHandler({OrderParticipantRules.ForbiddenException.class,
            OrderApplicationService.SelfPurchaseException.class,
            OrderApplicationService.AccountInactiveException.class})
    public ResponseEntity<ApiResponse<Void>> forbidden(RuntimeException exception) {
        String code = exception instanceof OrderApplicationService.SelfPurchaseException
                ? "SELF_PURCHASE_FORBIDDEN" : "FORBIDDEN";
        return response(HttpStatus.FORBIDDEN, code, "无权执行该操作");
    }

    @ExceptionHandler(OrderApplicationService.OrderItemNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> itemNotFound() {
        return response(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "商品不存在");
    }

    @ExceptionHandler(OrderApplicationService.OrderNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> orderNotFound() {
        return response(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "订单不存在");
    }
    @ExceptionHandler(OrderApplicationService.DuplicatePendingException.class)
    public ResponseEntity<ApiResponse<Void>> duplicatePending() {
        return response(HttpStatus.CONFLICT, "ORDER_DUPLICATE_PENDING", "该商品已有待确认申请");
    }
    @ExceptionHandler(OrderApplicationService.OrderUserBlockedException.class)
    public ResponseEntity<ApiResponse<Void>> blocked() {
        return response(HttpStatus.CONFLICT, "USER_BLOCKED", "对方或您已设置屏蔽，无法下单或接单");
    }
    @ExceptionHandler(OrderApplicationService.OrderBlockUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> blockUnavailable() {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "BLOCK_SERVICE_UNAVAILABLE", "拉黑状态服务暂不可用，请稍后重试");
    }

    @ExceptionHandler(OrderApplicationService.ConversationRequiredException.class)
    public ResponseEntity<ApiResponse<Void>> conversationRequired() {
        return response(HttpStatus.CONFLICT, "ORDER_CONVERSATION_REQUIRED", "请先点击咨询卖家，沟通约定时间地点后再下单。");
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> itemFailure(BizException exception) {
        return response(exception.getErrorCode().status(), exception.getErrorCode().name(), exception.getMessage());
    }

    @ExceptionHandler(com.campusmarket.m05message.service.M05Exception.class)
    public ResponseEntity<ApiResponse<Void>> messageFailure(com.campusmarket.m05message.service.M05Exception exception) {
        return ResponseEntity.status(exception.status()).body(ApiResponse.error(exception.code(), exception.getMessage()));
    }

    @ExceptionHandler(OrderApplicationService.OrderConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict() {
        return response(HttpStatus.CONFLICT, "ORDER_STATE_CONFLICT", "商品状态已变化，请刷新后重试");
    }

    private static ResponseEntity<ApiResponse<Void>> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ApiResponse.error(code, message));
    }
}
