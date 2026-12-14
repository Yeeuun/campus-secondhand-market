package com.campusmarket.m05message.service;

public class M05Exception extends RuntimeException {
    private final int status;
    private final String code;
    public M05Exception(int status, String code, String message) { super(message); this.status=status; this.code=code; }
    public int status() { return status; }
    public String code() { return code; }
}
