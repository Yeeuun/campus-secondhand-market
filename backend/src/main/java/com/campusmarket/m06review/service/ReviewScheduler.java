package com.campusmarket.m06review.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.LocalDateTime;

@Component
@ConditionalOnProperty(name="d.scheduler.enabled",havingValue="true")
public class ReviewScheduler {
    private static final Logger log=LoggerFactory.getLogger(ReviewScheduler.class);
    private final OrderPort orders;
    private final ReviewService reviews;
    private final Clock clock;
    private final int batch;
    public ReviewScheduler(OrderPort orders,ReviewService reviews,Clock clock,@Value("${d.scheduler.batch-size:100}") int batch) {
        if(batch<1 || batch>1000) throw new IllegalArgumentException("scheduler batch-size must be 1..1000");
        this.orders=orders;this.reviews=reviews;this.clock=clock.withZone(java.time.ZoneId.of("Asia/Shanghai"));this.batch=batch;
    }
    @Scheduled(fixedDelayString="${d.scheduler.delay-ms:60000}")
    public void runOnce() {
        long cursor=0;int filled=0,failed=0;
        var cutoff=LocalDateTime.now(clock).minusDays(7);
        while(true) {
            var ids=orders.overdueIds(cutoff,cursor,batch);
            if(ids.isEmpty()) break;
            for(long id:ids) {
                cursor=id;
                try { filled+=reviews.fillOverdue(id); }
                catch(Exception e) { failed++;log.error("Default review failed orderId={}; retry next scan",id,e); }
            }
        }
        log.info("Default review scan finished filled={} failed={} lastOrderId={}",filled,failed,cursor);
    }
}
