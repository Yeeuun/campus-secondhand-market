package com.campusmarket.m04order.entity;

/** Stable design values; persistence annotations belong to the later repository integration. */
public enum OrderStatus {
    PENDING_CONFIRM("pending_confirm"),
    PENDING_TRADE("pending_trade"),
    COMPLETED("completed"),
    REJECTED("rejected"),
    CANCELLED("cancelled");

    private final String value;

    OrderStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
