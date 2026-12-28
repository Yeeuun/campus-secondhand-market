package com.campusmarket.common.ai;

import java.util.ArrayDeque;
import java.util.function.LongSupplier;
import static com.campusmarket.common.ai.AiException.Code.*;

/** One guard per configured model, shared by routes pointing to that model. */
final class AiCallGuard {
    record Ticket(long generation, boolean probe) {}
    private final int limit, threshold;
    private final long cooldownNanos;
    private final LongSupplier clock;
    private final ArrayDeque<Long> calls = new ArrayDeque<>();
    private int failures;
    private long generation, openedAt;
    private boolean open, probing;

    AiCallGuard(int limit, int threshold, long cooldownMs, LongSupplier clock) {
        this.limit = limit;
        this.threshold = threshold;
        this.cooldownNanos = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(cooldownMs);
        this.clock = clock;
    }

    private void expire(long now) {
        while (!calls.isEmpty() && now - calls.peekFirst() >= 60_000_000_000L) calls.removeFirst();
    }

    synchronized AiGateway.Availability availability() {
        long now = clock.getAsLong();
        expire(now);
        if (probing) return AiGateway.Availability.PROBE_IN_PROGRESS;
        if (open && now - openedAt < cooldownNanos) return AiGateway.Availability.CIRCUIT_OPEN;
        if (calls.size() >= limit) return AiGateway.Availability.RATE_LIMITED;
        return AiGateway.Availability.AVAILABLE;
    }

    synchronized Ticket acquire() {
        var state = availability();
        if (state == AiGateway.Availability.RATE_LIMITED) throw new AiException(RATE_LIMITED);
        if (state != AiGateway.Availability.AVAILABLE) throw new AiException(CIRCUIT_OPEN);
        long now = clock.getAsLong();
        calls.addLast(now);
        if (open) {
            probing = true;
            return new Ticket(generation, true);
        }
        return new Ticket(generation, false);
    }

    synchronized void finish(Ticket ticket, boolean success) {
        if (ticket.generation() != generation) return;
        if (ticket.probe()) {
            probing = false;
            if (success) {
                open = false;
                failures = 0;
                generation++;
            } else {
                openedAt = clock.getAsLong();
                generation++;
            }
        } else if (!open) {
            if (success) failures = 0;
            else if (++failures >= threshold) {
                open = true;
                openedAt = clock.getAsLong();
                generation++;
            }
        }
    }
}
