package com.campusmarket.m06review.service;

import java.time.LocalDateTime;
import java.util.List;

/** C-owned query to implement before enabling D's automatic review scanner. */
public interface CompletedOrderQueryPort {
    List<Long> findCompletedBefore(LocalDateTime cutoff,long afterId,int limit);
}
