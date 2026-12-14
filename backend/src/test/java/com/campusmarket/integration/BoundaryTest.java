package com.campusmarket.integration;

import com.campusmarket.common.BusinessException;
import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m07report.dto.ReportInput;
import com.campusmarket.m06review.service.ReviewService;
import com.campusmarket.m07report.service.ReportService;
import com.campusmarket.m06review.service.ReviewScheduler;
import com.campusmarket.m06review.service.OrderPort;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes=com.campusmarket.CampusMarketApplication.class) @AutoConfigureMockMvc @ActiveProfiles("d-test")
@ContextConfiguration(classes=BoundaryTest.FixedTime.class)
class BoundaryTest extends DContractTest {
    @TestConfiguration static class FixedTime {
        @Bean @Primary Clock testClock() {return Clock.fixed(Instant.parse("2026-12-06T04:00:00Z"),ZoneId.of("Asia/Shanghai"));}
    }
    @Autowired ReviewService reviews;
    @Autowired ReportService reports;
    @Autowired OrderPort orders;
    @Autowired Clock clock;
    @Override @BeforeEach void seed() {super.seed();jdbc.update("UPDATE trade_order SET completed_at=? WHERE id=100",LocalDateTime.of(2026,12,5,12,0));}
    private void reviewStatus(int status,String body) throws Exception {
        mvc.perform(post("/api/v1/reviews").session(actor(1)).header("X-CSRF-TOKEN","test-token").contentType("application/json").content(body)).andExpect(status().is(status));
    }
    @Test void exactSevenDayDeadlineClosesManualReviewAndFillsBothOnce() throws Exception {
        jdbc.update("UPDATE trade_order SET completed_at='2026-11-29 12:00:00' WHERE id=100");
        reviewStatus(409,"{\"orderId\":100,\"level\":\"good\"}");
        assertEquals(2,reviews.fillOverdue(100)); assertEquals(0,reviews.fillOverdue(100));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM review WHERE is_auto_good=true",Integer.class));
    }
    @Test void unfinishedOrderAndInjectedAuthorAreRejected() throws Exception {
        jdbc.update("UPDATE trade_order SET status='pending_trade',completed_at=NULL WHERE id=100");
        reviewStatus(409,"{\"orderId\":100,\"level\":\"good\"}");
        reviewStatus(400,"{\"orderId\":100,\"level\":\"good\",\"fromUserId\":2}");
    }
    @Test void exactTwoHundredUnicodeCharactersAreAcceptedButTwoHundredOneAreNot() {
        assertNotNull(reviews.submit(1,new ReviewInput(100L,"good","😀".repeat(200),List.of())));
        var failure=assertThrows(BusinessException.class,()->reviews.submit(2,new ReviewInput(100L,"good","字".repeat(201),List.of())));
        assertEquals(400,failure.status);
    }
    @Test void wrongImageOwnershipUsageAndCountAreRejected() {
        jdbc.update("INSERT INTO demo_upload VALUES('/uploads/a.png',2,'review')");
        assertEquals("INVALID_IMAGE",assertThrows(BusinessException.class,()->reviews.submit(1,new ReviewInput(100L,"good","",List.of("/uploads/a.png")))).code);
        jdbc.update("UPDATE demo_upload SET owner_id=1,`usage`='item'");
        assertEquals("INVALID_IMAGE",assertThrows(BusinessException.class,()->reviews.submit(1,new ReviewInput(100L,"good","",List.of("/uploads/a.png")))).code);
        assertThrows(BusinessException.class,()->reviews.submit(1,new ReviewInput(100L,"good","",List.of("/uploads/a.png","/uploads/b.png","/uploads/c.png","/uploads/d.png"))));
        jdbc.update("UPDATE demo_upload SET `usage`='review'");
        assertEquals(List.of("/uploads/a.png"),reviews.submit(1,new ReviewInput(100L,"good","",List.of("/uploads/a.png"))).images());
    }
    @Test void bannedSessionAndOutsiderEligibilityAreBlocked() throws Exception {
        mvc.perform(get("/api/v1/reviews/eligibility").param("orderId","100").session(actor(3))).andExpect(status().isForbidden());
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=1");
        mvc.perform(get("/api/v1/reviews").param("itemId","10").session(actor(1))).andExpect(status().isUnauthorized());
    }
    @Test void queryRequiresSingleFilterAndValidPagination() throws Exception {
        mvc.perform(get("/api/v1/reviews").session(actor(1))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/reviews").session(actor(1)).param("itemId","10").param("userId","2")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/reviews").session(actor(1)).param("itemId","10").param("pageSize","101")).andExpect(status().isBadRequest());
    }
    @Test void reportMissingTargetAndUnrelatedOrderAreRejected() {
        assertEquals(404,assertThrows(BusinessException.class,()->reports.submit(1,new ReportInput("item",999L,null,"other",""))).status);
        assertEquals(403,assertThrows(BusinessException.class,()->reports.submit(3,new ReportInput("order",100L,null,"trade_dispute",""))).status);
        assertEquals(400,assertThrows(BusinessException.class,()->reports.submit(1,new ReportInput("item",10L,null,"trade_dispute",""))).status);
        assertEquals(400,assertThrows(BusinessException.class,()->reports.submit(1,new ReportInput("user",3L,100L,"trade_dispute",""))).status);
    }
    @Test void rollingWindowCreatesNewReportAt24HoursAndQueuePersistsEResolution() {
        var first=reports.submit(1,new ReportInput("item",10L,null,"other","first"));
        jdbc.update("UPDATE report SET created_at=? WHERE id=?",LocalDateTime.of(2026,12,5,12,0),first.id());
        var second=reports.submit(1,new ReportInput("item",10L,null,"other","second"));
        assertNotEquals(first.id(),second.id());
        reports.resolve(second.id(),"processed","已核实并完成处置");
        assertEquals(1,reports.pending("processed",1,10).total());
        assertEquals("已核实并完成处置",reports.pending("processed",1,10).items().get(0).resolution());
    }
    @Test void concurrentManualReviewsProduceOneRecord() throws Exception {
        var values=concurrently(8,()-> {try {reviews.submit(1,new ReviewInput(100L,"good","",List.of()));return "saved";}catch(BusinessException e){return e.code;}});
        assertEquals(1,values.stream().filter("saved"::equals).count());
        assertEquals(7,values.stream().filter("REVIEW_EXISTS"::equals).count());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM review",Integer.class));
    }
    @Test void concurrentReportsUseOnePersistentRecord() throws Exception {
        var ids=concurrently(8,()->Long.toString(reports.submit(1,new ReportInput("item",10L,null,"other","" )).id()));
        assertEquals(1,new HashSet<>(ids).size());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM report",Integer.class));
    }
    @Test void schedulerPassesOneHundredOrdersAndOnlyFillsMissingSide() {
        reviews.submit(1,new ReviewInput(100L,"bad","人工评价保留",List.of()));
        jdbc.update("UPDATE trade_order SET completed_at='2026-11-28 12:00:00' WHERE id=100");
        for(int id=101;id<=205;id++) jdbc.update("INSERT INTO trade_order VALUES(?,10,1,2,'completed','2026-11-28 12:00:00')",id);
        var scheduler=new ReviewScheduler(orders,reviews,clock,100);
        scheduler.runOnce();scheduler.runOnce();
        assertEquals(212,jdbc.queryForObject("SELECT COUNT(*) FROM review",Integer.class));
        assertEquals("bad",jdbc.queryForObject("SELECT level FROM review WHERE order_id=100 AND from_user_id=1",String.class));
        assertEquals(211,jdbc.queryForObject("SELECT COUNT(*) FROM review WHERE is_auto_good=true",Integer.class));
    }
    private List<String> concurrently(int count,Callable<String> action) throws Exception {
        var pool=Executors.newFixedThreadPool(count);var start=new CountDownLatch(1);
        try {
            List<Future<String>> futures=new ArrayList<>();
            for(int i=0;i<count;i++) futures.add(pool.submit(()->{start.await();return action.call();}));
            start.countDown();List<String> values=new ArrayList<>();
            for(var future:futures) values.add(future.get(20,TimeUnit.SECONDS));
            return values;
        } finally {pool.shutdownNow();}
    }
}
