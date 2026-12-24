package com.campusmarket.integration.abcd;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.support.BusinessException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** D-local compatibility: leave ABC's common exception model untouched. */
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RestControllerAdvice(basePackages={"com.campusmarket.m06review","com.campusmarket.m07report","com.campusmarket.m09credit"})
public class DExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> business(BusinessException e) {
        return ResponseEntity.status(e.status).body(ApiResponse.error(e.code,e.getMessage()));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,org.springframework.web.bind.MethodArgumentNotValidException.class})
    ResponseEntity<ApiResponse<Void>> input(Exception e) { return business(BusinessException.invalid("请求参数不合法")); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> conflict(DataIntegrityViolationException e) {
        return business(BusinessException.conflict("DATA_CONFLICT","数据已改变，请刷新后重试"));
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiResponse<Void>> database(DataAccessException e) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("D 模块数据库操作失败",e);
        return business(new BusinessException(503,"TRANSACTION_RETRY","操作未完成，请刷新后重试"));
    }
}
