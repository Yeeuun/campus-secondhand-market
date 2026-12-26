package com.campusmarket.m04order.entity;

/** Source recorded when an order becomes cancelled. Rejection is a separate status. */
public enum CancelBy {
    BUYER("buyer"),
    SELLER("seller"),
    ADMIN("admin"),
    SYSTEM("system");

    private final String value;

    CancelBy(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
