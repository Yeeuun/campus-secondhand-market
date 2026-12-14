package com.campusmarket.integration.ab;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.controller.UploadController;
import com.campusmarket.m02item.support.BizException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Preserve B's upload failures when its storage is called through A's shared upload endpoint. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = UploadController.class)
public class UnifiedUploadExceptionHandler {
    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> business(BizException exception) {
        return ResponseEntity.status(exception.getErrorCode().status())
                .body(ApiResponse.error(exception.getErrorCode().name(), exception.getMessage()));
    }
}
