package com.campusmarket.m06review.service;


/** M04 Service adapter. All methods participate in the caller's transaction. */
public interface OrderPort {
    /** Lock the order in M04 and return a snapshot. No HTTP self-call. */
    com.campusmarket.m06review.dto.OrderSnapshot lock(long orderId);
    /** Ascending cursor of completed, overdue orders. M06 determines missing review sides. */
    java.util.List<Long> overdueIds(java.time.LocalDateTime cutoff, long afterId, int limit);
}
