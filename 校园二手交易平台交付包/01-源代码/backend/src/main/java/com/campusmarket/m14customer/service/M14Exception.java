package com.campusmarket.m14customer.service;

public final class M14Exception extends RuntimeException {
    private final int status;
    private final String code;
    public M14Exception(int status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    public int status() { return status; }
    public String code() { return code; }
    public static M14Exception invalid() { return new M14Exception(400, "INVALID_INPUT", "请求参数不合法"); }
    public static M14Exception forbidden() { return new M14Exception(403, "FORBIDDEN", "无权访问该内容"); }
    public static M14Exception unavailable() { return new M14Exception(503, "DEPENDENCY_UNAVAILABLE", "相关服务暂不可用"); }
}
