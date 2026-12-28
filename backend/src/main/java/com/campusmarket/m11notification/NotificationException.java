package com.campusmarket.m11notification;

public class NotificationException extends RuntimeException {
    private final int status;
    private final String code;
    public NotificationException(int status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    public int status() { return status; }
    public String code() { return code; }
}
