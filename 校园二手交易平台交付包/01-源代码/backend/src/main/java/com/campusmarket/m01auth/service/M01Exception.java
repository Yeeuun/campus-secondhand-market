package com.campusmarket.m01auth.service;

public final class M01Exception extends RuntimeException {
    private final int status;
    private final String code;
    public M01Exception(int status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    public int status() { return status; }
    public String code() { return code; }
    public static M01Exception invalid(String message) { return new M01Exception(400, "INVALID_INPUT", message); }
}
