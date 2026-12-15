package com.campusmarket.m04order.service;

/** Pending A-module contract. A must supply a trusted session-backed implementation. */
public interface OrderIdentityPort {
    Long currentUserId();
    void requireActiveAccount(long userId);
}
