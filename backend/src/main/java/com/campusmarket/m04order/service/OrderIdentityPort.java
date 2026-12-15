package com.campusmarket.m04order.service;

import java.util.Collection;

/** Pending A-module contract. A must supply a trusted session-backed implementation. */
public interface OrderIdentityPort {
    Long currentUserId();
    void requireActiveAccount(long userId);
    /** Lock all distinct accounts until the current writable transaction ends and require active status. */
    void lockAndRequireActiveAccounts(Collection<Long> userIds);
    /** Lock all participants; only the specified subset must be active. */
    void lockAccountsAndRequireActive(Collection<Long> userIds, Collection<Long> requiredActiveIds);
}
