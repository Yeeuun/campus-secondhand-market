package com.campusmarket.integration.abcd.support;

public class BusinessException extends RuntimeException {
    public final int status;
    public final String code;
    public BusinessException(int status, String code, String message) { super(message); this.status=status; this.code=code; }
    public static BusinessException invalid(String message) { return new BusinessException(400,"INVALID_INPUT",message); }
    public static BusinessException forbidden() { return new BusinessException(403,"FORBIDDEN","没有操作权限"); }
    public static BusinessException conflict(String code,String message) { return new BusinessException(409,code,message); }
}
