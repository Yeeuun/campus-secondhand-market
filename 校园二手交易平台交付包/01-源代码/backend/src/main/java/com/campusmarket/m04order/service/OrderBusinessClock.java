package com.campusmarket.m04order.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Shared M04 business time source; persisted DATETIME values use Beijing wall time. */
public final class OrderBusinessClock {
    private static final Clock CLOCK = Clock.system(ZoneId.of("Asia/Shanghai"));

    private OrderBusinessClock() {}

    public static LocalDateTime now() {
        return LocalDateTime.now(CLOCK);
    }
}
