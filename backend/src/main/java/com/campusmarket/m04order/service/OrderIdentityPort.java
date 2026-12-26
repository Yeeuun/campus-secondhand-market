package com.campusmarket.m04order.service;

import java.util.Collection;
import java.util.Map;

/** Pending A-module contract. A must supply a trusted session-backed implementation. */
public interface OrderIdentityPort {
    Long currentUserId();
    /** Public display names only, without account credentials or contact details. */
    Map<Long, String> publicNicknames(Collection<Long> userIds);
    void requireActiveAccount(long userId);
    /** Lock all distinct accounts until the current writable transaction ends and require active status. */
    void lockAndRequireActiveAccounts(Collection<Long> userIds);
    /** Lock all participants; only the specified subset must be active. */
    void lockAccountsAndRequireActive(Collection<Long> userIds, Collection<Long> requiredActiveIds);
}
