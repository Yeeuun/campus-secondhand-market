package com.campusmarket.m09credit.entity;

import java.time.LocalDateTime;

/** delta is the actual balance change; requestedDelta retains the rule weight even at a boundary. */
public record CreditLog(long id, long userId, int delta, int balance, int requestedDelta,
                        String reasonType, long refId, boolean voided, LocalDateTime createdAt) {}
