package com.campusmarket.integration;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m06review.entity.Review;
import com.campusmarket.m06review.service.ReviewService;
import com.campusmarket.m09credit.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** TC-P2-09: transactional HTTP/service acceptance on isolated H2, never the local MySQL. */
class CreditIntegrationTest extends DContractTest {
    @Autowired CreditService credit;
    @Autowired ReviewService reviews;
    @Autowired CreditBackfillService backfill;
    @SpyBean CreditAccountPort accounts;
    @SpyBean CreditGovernancePort governance;
    private long nextOrder = 1000, nextReport = 10000;
    @AfterEach void resetSpies() { reset(accounts, governance); }
    private Review review(String level) {
        long id = nextOrder++;
        jdbc.update("INSERT INTO trade_order VALUES(?,10,1,2,'completed',?)", id, LocalDateTime.now().minusHours(1));
        return reviews.submit(1, new ReviewInput(id, level, "交易体验", List.of()));
    }
    private long penalty(String reason, int deduction) {
        long id = nextReport++;
        jdbc.update("INSERT INTO report(id,reporter_id,target_type,target_id,reason,status,created_at,updated_at) VALUES(?,1,'user',2,'other','processed',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)", id);
        jdbc.update("INSERT INTO demo_credit_penalty VALUES(?,2,?,?)", id, reason, deduction);
        return id;
    }
    private int score() { return credit.summary(2).score(); }
    private long count() { return credit.logs(2,1,100).total(); }
    @Test void initialScoreAndPublicSummaryHaveNoPrivateData() throws Exception {
        mvc.perform(get("/api/v1/users/2/credit")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.score").value(100)).andExpect(jsonPath("$.data.label").value("信用极好"))
            .andExpect(jsonPath("$.data.lowCredit").value(false)).andExpect(jsonPath("$.data.email").doesNotExist());
        mvc.perform(get("/api/v1/users/999/credit")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/0/credit")).andExpect(status().isBadRequest());
    }
    @Test void manualRatingsAndNeutralEventAreRecorded() {
        review("good"); assertEquals(102,score());
        review("medium"); assertEquals(102,score());
        review("bad"); assertEquals(97,score()); assertEquals(3,count());
        var entries=credit.logs(2,1,10).items();
        assertEquals(List.of(-5,0,2),entries.stream().map(e->e.delta()).toList());
        assertEquals(List.of(97,102,102),entries.stream().map(e->e.balance()).toList());
    }
    @Test void defaultGoodAddsOneAndDoesNotRepeat() {
        jdbc.update("UPDATE trade_order SET completed_at=? WHERE id=100",LocalDateTime.now().minusDays(8));
        assertEquals(2,reviews.fillOverdue(100)); assertEquals(0,reviews.fillOverdue(100));
        assertEquals(101,score()); assertEquals(101,credit.summary(1).score());
        assertEquals("review",credit.logs(2,1,10).items().get(0).reasonType());
    }
    @Test void clampRetainsNominalWeightAndRecordsZeroActualDelta() {
        for(int i=0;i<12;i++) review("good");
        assertEquals(120,score()); assertEquals(0,credit.logs(2,1,10).items().get(0).delta());
        assertEquals(2,credit.logs(2,1,10).items().get(0).requestedDelta());
        for(int i=0;i<25;i++) review("bad");
        assertEquals(0,score()); assertEquals(0,credit.logs(2,1,10).items().get(0).delta());
        assertEquals(37,count());
    }
    @Test void labelsAndWarningUseDocumentedBoundaries() {
        for(int value:new int[]{0,59,60,79,80,99,100,120}) {
            jdbc.update("UPDATE `user` SET credit_score=? WHERE id=2",value);
            var summary=credit.summary(2);
            assertEquals(value<60,summary.lowCredit());
            assertEquals(value>=100?"信用极好":value>=60?"信用良好":"信用待观察",summary.label());
            assertEquals(value<60?"该用户近期信用偏低，请核实后再面交":"",summary.warning());
        }
    }
    @Test void effectiveReportDeductsOnceAndPendingOrInvalidPenaltiesFail() {
        long noShow=penalty("no_show_penalty",10), violation=penalty("violation_penalty",20);
        credit.applyReportPenalty(noShow); credit.applyReportPenalty(noShow); credit.applyReportPenalty(violation);
        assertEquals(70,score()); assertEquals(2,count());
        long pending=penalty("no_show_penalty",10);
        jdbc.update("UPDATE report SET status='pending' WHERE id=?",pending);
        assertThrows(BusinessException.class,()->credit.applyReportPenalty(pending));
        assertThrows(BusinessException.class,()->credit.applyReportPenalty(penalty("other",10)));
        assertThrows(BusinessException.class,()->credit.applyReportPenalty(penalty("violation_penalty",21)));
        assertThrows(BusinessException.class,()->credit.applyReportPenalty(penalty("no_show_penalty",15)));
        assertThrows(BusinessException.class,()->credit.applyReportPenalty(penalty("violation_penalty",15)));
        assertEquals(70,score());
    }
    @Test void concurrentPenaltyRetriesProduceOneLog() throws Exception {
        long id=penalty("no_show_penalty",10);
        concurrent(8,()->{credit.applyReportPenalty(id);return true;});
        assertEquals(90,score()); assertEquals(1,count());
    }
    @Test void concurrentReviewEventRetriesProduceOneLog() throws Exception {
        var event=review("bad");
        concurrent(8,()->{credit.reviewCreated(event);return true;});
        assertEquals(95,score()); assertEquals(1,count());
    }
    @Test void concurrentDifferentAccountsCanScoreNewSources() throws Exception {
        var sequence=new java.util.concurrent.atomic.AtomicLong(90000);
        concurrent(8,()->{
            long id=sequence.incrementAndGet(), recipient=id%2==0?1:2;
            credit.reviewCreated(new Review(id,id,10,recipient==1?2:1,recipient,"good","",List.of(),false,LocalDateTime.now()));
            return true;
        });
        assertEquals(108,score()); assertEquals(108,credit.summary(1).score());
        assertEquals(8,jdbc.queryForObject("SELECT COUNT(*) FROM credit_score_log",Integer.class));
    }
    @Test void repeatedReportCannotChangeItsDeduction() {
        long id=penalty("violation_penalty",10); credit.applyReportPenalty(id);
        jdbc.update("UPDATE demo_credit_penalty SET deduction=20 WHERE report_id=?",id);
        assertEquals("PENALTY_CONFLICT",assertThrows(BusinessException.class,()->credit.applyReportPenalty(id)).code);
        assertEquals(90,score()); assertEquals(1,count());
    }
    @Test void hideReplaysCappedHistoryInsteadOfSimplyReversingWeight() {
        var first=review("good");
        for(int i=0;i<11;i++) review("good");
        review("bad"); assertEquals(115,score());
        credit.hideReview(4,first.id(),"核实为恶意刷分");
        assertEquals(115,score()); assertEquals(14,count());
        var adjustment=credit.logs(2,1,10).items().get(0);
        assertEquals("review_hidden_recalc",adjustment.reasonType()); assertEquals(0,adjustment.delta());
        assertEquals(12,reviews.list(null,2L,1,100).total());
        assertEquals(12,reviews.list(10L,null,1,100).total());
        credit.hideReview(4,first.id(),"重试"); assertEquals(14,count());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM audit_log",Integer.class));
        assertNotNull(jdbc.queryForObject("SELECT id FROM review WHERE id=? AND is_hidden=TRUE",Long.class,first.id()));
    }
    @Test void hideAtLowerBoundaryReplaysInOriginalOrder() {
        var first=review("bad");
        for(int i=0;i<20;i++) review("bad");
        review("good"); assertEquals(2,score());
        credit.hideReview(4,first.id(),"核实辱骂恶意差评");
        assertEquals(2,score());
    }
    @Test void hideBadReviewRestoresScoreButKeepsEffectivePenalty() {
        var bad=review("bad"); credit.applyReportPenalty(penalty("violation_penalty",20));
        credit.hideReview(4,bad.id(),"核实广告");
        assertEquals(80,score());
        assertEquals(5,credit.logs(2,1,10).items().get(0).delta());
    }
    @Test void concurrentHideOnlyAuditsAndRecalculatesOnce() throws Exception {
        var bad=review("bad");
        concurrent(8,()->{credit.hideReview(4,bad.id(),"核实恶意评价");return true;});
        assertEquals(100,score()); assertEquals(2,count());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM audit_log",Integer.class));
    }
    @Test void auditFailureRollsBackVisibilityScoreAndLogs() {
        var bad=review("bad");
        doThrow(new IllegalStateException("audit unavailable")).when(governance).auditReviewHidden(anyLong(),anyLong(),anyString(),any());
        assertThrows(IllegalStateException.class,()->credit.hideReview(4,bad.id(),"恶意评价"));
        assertEquals(95,score()); assertEquals(1,count());
        assertFalse(jdbc.queryForObject("SELECT is_hidden FROM review WHERE id=?",Boolean.class,bad.id()));
        assertFalse(credit.logs(2,1,10).items().get(0).voided());
    }
    @Test void scoringFailureRollsBackReviewInsertAndLog() {
        doThrow(new IllegalStateException("account unavailable")).when(accounts).saveScore(anyLong(),anyInt());
        assertThrows(IllegalStateException.class,()->review("good"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM review",Integer.class));
        assertEquals(0,count()); assertEquals(100,score());
    }
    @Test void selfLogsRequireSessionIgnoreRequestedOtherUserAndValidatePages() throws Exception {
        review("good");
        mvc.perform(get("/api/v1/users/me/credit-logs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/credit-logs").session(actor(1)).param("userId","2"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/users/me/credit-logs").session(actor(2)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].userId").value(2));
        mvc.perform(get("/api/v1/users/me/credit-logs").session(actor(2)).param("pageSize","101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users/me/credit-logs").session(actor(2)).param("page","0")).andExpect(status().isBadRequest());
    }
    @Test void hideEndpointRequiresRealAdminCsrfAndNonblankReason() throws Exception {
        var bad=review("bad"); String path="/api/v1/admin/reviews/"+bad.id()+"/hide";
        mvc.perform(put(path).contentType("application/json").content("{\"reason\":\"广告\"}")).andExpect(status().isUnauthorized());
        mvc.perform(put(path).session(actor(1)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content("{\"reason\":\"广告\"}"))
            .andExpect(status().isForbidden());
        jdbc.update("INSERT INTO demo_credit_admin VALUES(4)");
        mvc.perform(put(path).session(actor(4)).contentType("application/json").content("{\"reason\":\"广告\"}")).andExpect(status().isForbidden());
        mvc.perform(put(path).session(actor(4)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content("{\"reason\":\" \"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(put(path).session(actor(4)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content("{\"reason\":\"核实为广告\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.score").value(100));
        assertEquals("核实为广告",jdbc.queryForObject("SELECT reason FROM audit_log",String.class));
    }
    @Test void backfillCanResumeAndDoesNotRescoreHiddenOrExistingReviews() {
        var good=review("good"); review("bad");
        jdbc.update("DELETE FROM credit_score_log"); jdbc.update("UPDATE `user` SET credit_score=100");
        long cursor=backfill.page(0); assertTrue(cursor>good.id()); assertEquals(97,score());
        assertEquals(cursor,backfill.page(cursor)); assertEquals(cursor,backfill.page(0)); assertEquals(2,count());
        credit.hideReview(4,good.id(),"刷分"); backfill.page(0);
        assertEquals(95,score()); assertEquals(3,count());
    }
    private <T> void concurrent(int count,Callable<T> action) throws Exception {
        var pool=Executors.newFixedThreadPool(count); var start=new CountDownLatch(1);
        try {
            List<Future<T>> tasks=new ArrayList<>();
            for(int i=0;i<count;i++) tasks.add(pool.submit(()->{start.await();return action.call();}));
            start.countDown(); for(var task:tasks) task.get(30,TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
    }
}
