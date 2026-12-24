package com.campusmarket.integration;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m06review.repository.JdbcReviewRepository;
import com.campusmarket.m06review.service.*;
import com.campusmarket.m07report.dto.ReportInput;
import com.campusmarket.m07report.repository.JdbcReportRepository;
import com.campusmarket.m07report.service.*;
import com.campusmarket.m10audit.AiAuditIntake;
import java.time.*;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

class ReviewReportBoundaryTest extends DContractTest {
    @Autowired OrderPort orders;
    @Autowired ImagePort images;
    @Autowired JdbcReviewRepository reviewRepository;
    @Autowired JdbcReportRepository reportRepository;
    @Autowired TargetPort targets;
    @Autowired AiAuditIntake audit;
    @Autowired ApplicationEventPublisher events;
    @Autowired PlatformTransactionManager manager;
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026,12,23,12,0);
    private Clock clock(LocalDateTime now) { return Clock.fixed(now.atZone(ZoneId.of("Asia/Shanghai")).toInstant(), ZoneId.of("Asia/Shanghai")); }

    @ParameterizedTest @CsvSource({"-1,true", "0,false", "1,false"})
    void sevenDayBoundaryHandsOffFromManualToDefaultAtTheExactMicrosecond(int micros, boolean manualAllowed) {
        jdbc.update("UPDATE trade_order SET completed_at=? WHERE id=100", DEADLINE.minusDays(7));
        var reviews = new ReviewService(orders,images,reviewRepository,clock(DEADLINE.plusNanos(micros*1000L)),events);
        var tx = new TransactionTemplate(manager);
        assertEquals(manualAllowed, tx.execute(status -> reviews.eligibility(1,100)).canReview());
        if (manualAllowed) {
            tx.execute(status -> reviews.submit(1,new ReviewInput(100L,"good","",List.of())));
            assertEquals(0, tx.execute(status -> reviews.fillOverdue(100)).intValue());
            assertEquals(102,jdbc.queryForObject("SELECT credit_score FROM `user` WHERE id=2",Integer.class));
        } else {
            assertEquals("REVIEW_EXPIRED", assertThrows(BusinessException.class, () ->
                    tx.execute(status -> reviews.submit(1,new ReviewInput(100L,"good","",List.of())))).code);
            assertEquals(2,tx.execute(status -> reviews.fillOverdue(100)).intValue());
            assertEquals(0,tx.execute(status -> reviews.fillOverdue(100)).intValue());
            assertEquals(101,jdbc.queryForObject("SELECT credit_score FROM `user` WHERE id=2",Integer.class));
        }
    }

    @ParameterizedTest @CsvSource({"-1,true", "0,false", "1,false"})
    void reportAtTwentyFourHoursCreatesANewReportRatherThanMerging(int elapsedMicros, boolean duplicate) {
        LocalDateTime created = DEADLINE.minusHours(24).minusNanos(elapsedMicros*1000L);
        jdbc.update("INSERT INTO report(id,reporter_id,target_type,target_id,reason,status,created_at,updated_at) VALUES(900,1,'item',10,'other','pending',?,?)",created,created);
        var reports = new ReportService(reportRepository,targets,clock(DEADLINE),audit);
        var result = new TransactionTemplate(manager).execute(status -> reports.submitResult(1,new ReportInput("item",10L,null,"other","")));
        assertEquals(duplicate,result.duplicate());
        if (duplicate) assertEquals(900,result.report().id()); else assertNotEquals(900,result.report().id());
        assertEquals(duplicate ? 1 : 2,jdbc.queryForObject("SELECT COUNT(*) FROM report",Integer.class));
    }
}
