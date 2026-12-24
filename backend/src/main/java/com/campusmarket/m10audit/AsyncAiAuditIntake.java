package com.campusmarket.m10audit;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
class AsyncAiAuditIntake implements AiAuditIntake {
    private static final Logger log = LoggerFactory.getLogger(AsyncAiAuditIntake.class);
    private final ThreadPoolExecutor modelWorkers =
            new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64));
    private final ThreadPoolExecutor resultWriter =
            new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(128));
    private final ScheduledExecutorService maintenance = Executors.newSingleThreadScheduledExecutor();
    private final AuditModel model;
    private final AiAuditRepository records;
    private final ApplicationEventPublisher events;

    AsyncAiAuditIntake(AuditModel model, AiAuditRepository records, ApplicationEventPublisher events) {
        this.model = model;
        this.records = records;
        this.events = events;
    }

    @Override
    public void submit(Target target, long targetId, String sourceKey, String redactedText, List<String> imageRefs) {
        Objects.requireNonNull(target);
        Objects.requireNonNull(redactedText);
        if (targetId <= 0 || sourceKey == null || sourceKey.isBlank() || sourceKey.length() > 80) {
            throw new IllegalArgumentException("Invalid AI audit source");
        }
        var images = List.copyOf(imageRefs);
        var submittedAt = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        Runnable dispatch = () -> write(target, targetId, () -> {
            if (records.reserve(target, targetId, sourceKey, submittedAt)) {
                dispatch(target, targetId, sourceKey, redactedText, images);
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { dispatch.run(); }
            });
        } else {
            dispatch.run();
        }
    }

    private void dispatch(Target target, long id, String key, String text, List<String> images) {
        var result = new CompletableFuture<AuditModel.Result>();
        Future<?> task;
        try {
            task = modelWorkers.submit(() -> {
                try {
                    var inspected = model.inspect(target, text, images);
                    if (target == Target.conversation && key.matches("m05:[0-9]+:[0-9]+")) {
                        String provider = model instanceof DeepSeekAuditModel ? "deepseek"
                                : model instanceof LocalAuditModel ? "local" : "other";
                        log.info("M10 conversation model response validated target={} source={} provider={}", id, key, provider);
                    }
                    result.complete(inspected);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    result.completeExceptionally(error);
                } catch (RuntimeException error) {
                    result.completeExceptionally(error);
                }
            });
        } catch (RejectedExecutionException error) {
            records.store(target, id, key, null, "审核服务繁忙，请人工复核。");
            return;
        }
        result.orTimeout(8, TimeUnit.SECONDS).whenComplete((value, error) -> {
            if (error != null) {
                task.cancel(true);
                modelWorkers.purge();
            }
            write(target, id, () -> {
                String failure = error instanceof TimeoutException
                        ? "模型调用超时，请人工复核。" : "模型调用失败，请人工复核。";
                records.store(target, id, key, value, failure);
            });
        });
    }

    private void write(Target target, long id, Runnable action) {
        try {
            resultWriter.execute(() -> {
                try {
                    action.run();
                } catch (RuntimeException error) {
                    log.error("M10 result storage failed for {} #{}", target, id, error);
                }
            });
        } catch (RejectedExecutionException error) {
            log.error("M10 result storage queue unavailable for {} #{}", target, id, error);
        }
    }

    @PostConstruct
    void startMaintenance() {
        maintenance.scheduleWithFixedDelay(() -> maintain(this::deliverConversationRisks), 2, 2, TimeUnit.SECONDS);
        maintenance.scheduleWithFixedDelay(() -> maintain(this::recoverExpired), 30, 30, TimeUnit.SECONDS);
    }

    private void maintain(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            log.error("M10 maintenance attempt failed", failure);
        }
    }

    void deliverConversationRisks() {
        try {
            for (var delivery : records.dueRiskDeliveries(LocalDateTime.now(ZoneId.of("Asia/Shanghai")))) {
                try {
                    events.publishEvent(new ConversationRiskDetected(delivery.conversationId(), delivery.sourceKey()));
                    records.rescheduleRiskDelivery(delivery.id(), null);
                } catch (RuntimeException failure) {
                    log.error("M10 conversation risk delivery failed for audit #{}", delivery.id(), failure);
                    records.rescheduleRiskDelivery(delivery.id(),
                            LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusSeconds(15));
                }
            }
        } catch (org.springframework.jdbc.BadSqlGrammarException missingMigration) {
            log.debug("M10 risk delivery requires V013", missingMigration);
        }
    }

    void recoverExpired() {
        try {
            records.recoverExpired(LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusSeconds(30));
        } catch (org.springframework.jdbc.BadSqlGrammarException missingMigration) {
            log.debug("M10 recovery requires the AI audit migration", missingMigration);
        }
    }

    @PreDestroy
    void stop() {
        maintenance.shutdownNow();
        modelWorkers.shutdownNow();
        resultWriter.shutdown();
    }
}
