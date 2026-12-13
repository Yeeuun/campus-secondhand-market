package com.campusmarket.d;

import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice(assignableTypes={DController.class,DemoController.class})
public class ApiErrors {
    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Domain.Envelope<Void>> business(BusinessException e) {return ResponseEntity.status(e.status).body(new Domain.Envelope<>(e.code,e.getMessage(),null));}
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,MethodArgumentTypeMismatchException.class,MaxUploadSizeExceededException.class})
    ResponseEntity<Domain.Envelope<Void>> input(Exception e) {return business(BusinessException.invalid("请求字段、JSON 或文件大小不符合约定"));}
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Domain.Envelope<Void>> conflict(DataIntegrityViolationException e) {
        LoggerFactory.getLogger(getClass()).warn("Database constraint rejected write",e);
        return business(BusinessException.conflict("DATA_CONFLICT","数据已改变，请刷新后重试"));
    }
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Domain.Envelope<Void>> database(DataAccessException e) {
        LoggerFactory.getLogger(getClass()).error("Database operation failed",e);
        return business(new BusinessException(503,"TRANSACTION_RETRY","操作未完成，请刷新后重试"));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<Domain.Envelope<Void>> unexpected(Exception e) {
        LoggerFactory.getLogger(getClass()).error("D module request failed",e);
        return business(new BusinessException(500,"INTERNAL_ERROR","服务暂时异常，请稍后重试"));
    }
}
