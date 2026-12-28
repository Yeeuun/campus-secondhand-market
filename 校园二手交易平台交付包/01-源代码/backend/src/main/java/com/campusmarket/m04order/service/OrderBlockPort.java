package com.campusmarket.m04order.service;

/** Read after locking both accounts in the caller's READ_COMMITTED transaction. */
public interface OrderBlockPort {
    boolean isEitherBlocked(long first, long second);
}
