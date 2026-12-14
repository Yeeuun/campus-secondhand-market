package com.campusmarket.common;


import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> invalidBean(Exception e) { return business(BusinessException.invalid("请求参数不合法")); }
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> business(BusinessException e) {return ResponseEntity.status(e.status).body(new ApiResponse<>(e.code,e.getMessage(),null));}
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,MethodArgumentTypeMismatchException.class,MaxUploadSizeExceededException.class})
    ResponseEntity<ApiResponse<Void>> input(Exception e) {return business(BusinessException.invalid("请求字段、JSON 或文件大小不符合约定"));}
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> conflict(DataIntegrityViolationException e) {
        LoggerFactory.getLogger(getClass()).warn("Database constraint rejected write",e);
        return business(BusinessException.conflict("DATA_CONFLICT","数据已改变，请刷新后重试"));
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiResponse<Void>> database(DataAccessException e) {
        LoggerFactory.getLogger(getClass()).error("Database operation failed",e);
        return business(new BusinessException(503,"TRANSACTION_RETRY","操作未完成，请刷新后重试"));
    }
    @ExceptionHandler(com.campusmarket.m01auth.service.M01Exception.class)
    ResponseEntity<ApiResponse<Void>> identity(com.campusmarket.m01auth.service.M01Exception e) {
        return ResponseEntity.status(e.status()).body(ApiResponse.error(e.code(),e.getMessage()));
    }
    @ExceptionHandler(com.campusmarket.m02item.support.BizException.class)
    ResponseEntity<ApiResponse<Void>> item(com.campusmarket.m02item.support.BizException e) {
        return ResponseEntity.status(e.getErrorCode().status()).body(ApiResponse.error(e.getErrorCode().name(),e.getMessage()));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception e) {
        LoggerFactory.getLogger(getClass()).error("Request failed",e);
        return business(new BusinessException(500,"INTERNAL_ERROR","服务暂时异常，请稍后重试"));
    }
}
