package com.campusmarket.m14customer.service;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Per-user sliding window for this application instance. Bounded keys, fail closed at capacity. */
final class UserCallLimiter {
    private final Map<Long, ArrayDeque<Long>> calls = new HashMap<>();
    private final int limit;
    private final LongSupplier clock;
    private static final long WINDOW = TimeUnit.MINUTES.toNanos(1);
    UserCallLimiter(int limit, LongSupplier clock) { this.limit = limit; this.clock = clock; }

    private void expire(ArrayDeque<Long> queue, long now) {
        while (!queue.isEmpty() && now - queue.peekFirst() >= WINDOW) queue.removeFirst();
    }
    synchronized boolean available(long user) {
        var queue = calls.get(user);
        if (queue == null) return true;
        expire(queue, clock.getAsLong());
        return queue.size() < limit;
    }
    synchronized long retryAfterSeconds(long user) {
        var queue = calls.get(user);
        if (queue == null) return 0;
        long now = clock.getAsLong();
        expire(queue, now);
        if (queue.size() < limit) return 0;
        long remaining = WINDOW - (now - queue.peekFirst());
        return Math.max(1, (remaining + 999_999_999L) / 1_000_000_000L);
    }
    synchronized boolean acquire(long user) {
        long now = clock.getAsLong();
        if (!calls.containsKey(user) && calls.size() >= 10000) {
            calls.values().forEach(queue -> expire(queue, now));
            calls.entrySet().removeIf(entry -> entry.getValue().isEmpty());
            if (calls.size() >= 10000) return false;
        }
        var queue = calls.computeIfAbsent(user, ignored -> new ArrayDeque<>());
        expire(queue, now);
        if (queue.size() >= limit) return false;
        queue.addLast(now);
        return true;
    }
}
