package com.campusmarket.m01auth.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.mail.MailDeliveryException;
import com.campusmarket.m01auth.service.M01Exception;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.MissingServletRequestParameterException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="com.campusmarket.m01auth.controller")
public class M01ExceptionHandler {
    @ExceptionHandler(M01Exception.class)
    public ResponseEntity<ApiResponse<Void>> business(M01Exception failure) {
        return ResponseEntity.status(failure.status()).body(ApiResponse.error(failure.code(),failure.getMessage()));
    }
    @ExceptionHandler(MailDeliveryException.class)
    public ResponseEntity<ApiResponse<Void>> mail() {
        return ResponseEntity.status(503).body(ApiResponse.error("MAIL_UNAVAILABLE","邮件服务暂不可用，请稍后重试"));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiResponse<Void>> database() {
        return ResponseEntity.status(503).body(ApiResponse.error("DATABASE_UNAVAILABLE","数据服务暂不可用"));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class, MaxUploadSizeExceededException.class})
    public ResponseEntity<ApiResponse<Void>> invalid() {
        return ResponseEntity.badRequest().body(ApiResponse.error("INVALID_INPUT","请求参数不合法或文件过大"));
    }
}
