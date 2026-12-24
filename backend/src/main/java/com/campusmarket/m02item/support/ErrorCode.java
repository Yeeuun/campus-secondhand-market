package com.campusmarket.m02item.support;

import org.springframework.http.HttpStatus;

/**
 * M02/M03 业务错误码，状态码语义对齐 docs/INTEGRATION.md §2：
 * 400 参数错误、401 未登录、403 越权、404 不存在、409 状态冲突、503 外部依赖不可用。
 */
public enum ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST),
    INVALID_IMAGE(HttpStatus.BAD_REQUEST),
    UPLOAD_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    SESSION_EXPIRED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND),
    SUBSCRIPTION_NOT_FOUND(HttpStatus.NOT_FOUND),
    CATEGORY_NOT_FOUND(HttpStatus.BAD_REQUEST),
    ITEM_STATE_CONFLICT(HttpStatus.CONFLICT),
    WANTED_POST_NOT_FOUND(HttpStatus.NOT_FOUND),
    WANTED_POST_STATE_CONFLICT(HttpStatus.CONFLICT);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
