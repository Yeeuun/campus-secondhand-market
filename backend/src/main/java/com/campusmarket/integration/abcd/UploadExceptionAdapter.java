package com.campusmarket.integration.abcd;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.controller.UploadController;
import com.campusmarket.m02item.support.BizException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Preserve B's upload validation errors when A's shared controller delegates to B. */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RestControllerAdvice(assignableTypes=UploadController.class)
public class UploadExceptionAdapter {
    @ExceptionHandler(BizException.class)
    ResponseEntity<ApiResponse<Void>> upload(BizException e) {
        return ResponseEntity.status(e.getErrorCode().status()).body(ApiResponse.error(e.getErrorCode().name(),e.getMessage()));
    }
}
