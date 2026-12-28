package com.campusmarket.m02item.support;

/** 业务异常，由模块内异常处理器转换为对应的 HTTP 状态码与 code。 */
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
