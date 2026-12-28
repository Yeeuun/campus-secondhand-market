package com.campusmarket.m04order.service;

import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.repository.TradeOrderRepository.DueOrder;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Scans keyset pages; each order is processed in an independent short transaction. */
@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderAutoCompletionScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(OrderAutoCompletionScheduler.class);
    private static final String TASK_NAME = "m04-auto-complete";
    private static final ZoneId PROJECT_ZONE = ZoneId.of("Asia/Shanghai");
    private final TradeOrderRepository orders;
    private final OrderAutoCompletionService completion;
    private final int batchSize;

    public OrderAutoCompletionScheduler(TradeOrderRepository orders,
                                        OrderAutoCompletionService completion,
                                        @Value("${m04.order.auto-complete.batch-size:100}") int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("Auto-completion batch size must be positive");
        }
        this.orders = orders;
        this.completion = completion;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${m04.order.auto-complete.interval-ms:60000}",
            initialDelayString = "${m04.order.auto-complete.initial-delay-ms:60000}")
    public void scheduledRun() {
        try {
            runOnce(LocalDateTime.now(PROJECT_ZONE));
        } catch (Exception exception) {
            LOG.error("task={} failed before completing scan: {}", TASK_NAME,
                    exception.toString(), exception);
        }
    }

    /** Explicit time allows deterministic tests without waiting 72 hours. */
    public ScanResult runOnce(LocalDateTime now) {
        if (now == null) {
            throw new IllegalArgumentException("Current time is required");
        }
        LocalDateTime startedAt = LocalDateTime.now(PROJECT_ZONE);
        LocalDateTime cutoff = now.minusHours(72);
        int scanned = 0, completed = 0, failed = 0;
        DueOrder cursor = null;
        while (true) {
            List<DueOrder> batch = orders.findDueAfter(cutoff, cursor, batchSize);
            if (batch.isEmpty()) {
                break;
            }
            for (DueOrder due : batch) {
                scanned++;
                try {
                    if (completion.completeIfDue(due.id(), now)) {
                        completed++;
                    }
                } catch (Exception exception) {
                    failed++;
                    LOG.warn("task={} orderId={} failed: {}", TASK_NAME, due.id(),
                            exception.toString());
                }
            }
            cursor = batch.get(batch.size() - 1);
            if (batch.size() < batchSize) {
                break;
            }
        }
        LocalDateTime endedAt = LocalDateTime.now(PROJECT_ZONE);
        LOG.info("task={} startedAt={} endedAt={} scanned={} completed={} failed={}",
                TASK_NAME, startedAt, endedAt, scanned, completed, failed);
        return new ScanResult(startedAt, endedAt, scanned, completed, failed);
    }

    public record ScanResult(LocalDateTime startedAt, LocalDateTime endedAt,
                             int scanned, int completed, int failed) {}
}
