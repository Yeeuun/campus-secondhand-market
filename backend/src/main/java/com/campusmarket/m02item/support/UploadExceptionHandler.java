package com.campusmarket.m02item.support;

import com.campusmarket.common.ApiResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * 上传相关异常单独作为全局 Advice：multipart 解析发生在进入 Controller 之前，
 * 此时没有 handler，带 basePackages 限定的 Advice 不会生效，会落到团队 500 兜底。
 * 这里只接管 multipart 异常，不影响其他模块的异常处理。
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class UploadExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleSize(MaxUploadSizeExceededException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(ErrorCode.INVALID_IMAGE.name(), "单张图片不得超过 5MB"));
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMultipart(MultipartException exception) {
        if (isSizeExceeded(exception)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ErrorCode.INVALID_IMAGE.name(), "单张图片不得超过 5MB"));
        }
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(ErrorCode.INVALID_INPUT.name(), "请使用 multipart/form-data 上传图片"));
    }

    private boolean isSizeExceeded(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            String name = current.getClass().getSimpleName();
            if (name.contains("SizeLimitExceeded") || name.contains("FileSizeLimitExceeded")) {
                return true;
            }
        }
        return false;
    }
}
