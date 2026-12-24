package com.campusmarket.m09credit.service;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.integration.abcd.support.Validation;
import com.campusmarket.m06review.entity.Review;
import com.campusmarket.m06review.service.ReviewModerationService;
import com.campusmarket.m09credit.dto.CreditSummary;
import com.campusmarket.m09credit.entity.CreditLog;
import com.campusmarket.m09credit.repository.JdbcCreditRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;

@Service
public class CreditService {
    private final CreditAccountPort accounts;
    private final CreditGovernancePort governance;
    private final JdbcCreditRepository logs;
    private final ReviewModerationService reviews;
    private final Clock clock;
    public CreditService(CreditAccountPort accounts, CreditGovernancePort governance,
                         JdbcCreditRepository logs, ReviewModerationService reviews, Clock clock) {
        this.accounts = accounts; this.governance = governance; this.logs = logs; this.reviews = reviews; this.clock = clock.withZone(java.time.ZoneId.of("Asia/Shanghai"));
    }
    public CreditSummary summary(long user) { return CreditSummary.of(Validation.id(user), accounts.score(user)); }
    public Page<CreditLog> logs(long user, int page, int size) {
        return logs.list(Validation.id(user), size, Validation.offset(page, size));
    }
    private int clamp(int score) { return Math.max(0, Math.min(120, score)); }

    /** Synchronous event: a scoring failure rolls the review back, including automatic reviews. */
    @EventListener
    @Transactional
    public void reviewCreated(Review review) {
        int before = accounts.lockScore(review.toUserId());
        int weight = review.isAutoGood() ? 1 : switch (review.level()) {
            case "good" -> 2; case "medium" -> 0; case "bad" -> -5;
            default -> throw BusinessException.invalid("评价等级无效");
        };
        int balance = clamp(before + weight);
        if (!logs.append(review.toUserId(), balance - before, balance, weight,
            "review", "review", review.id(), LocalDateTime.now(clock))) return;
        accounts.saveScore(review.toUserId(), balance);
    }

    /** M08 calls in the same transaction as report adjudication. No public arbitrary-deduction API. */
    @Transactional
    public CreditSummary applyReportPenalty(long reportId) {
        Validation.id(reportId);
        var penalty = governance.lockConfirmedPenalty(reportId);
        Validation.id(penalty.userId());
        if (!("no_show_penalty".equals(penalty.reasonType()) && penalty.deduction() == 10
                || "violation_penalty".equals(penalty.reasonType()) && Set.of(10, 20).contains(penalty.deduction())))
            throw BusinessException.invalid("举报处罚须按举报类型固定扣分");
        int before = accounts.lockScore(penalty.userId());
        int balance = clamp(before - penalty.deduction());
        if (!logs.append(penalty.userId(), balance - before, balance, -penalty.deduction(), penalty.reasonType(), "report", reportId, LocalDateTime.now(clock))) {
            var prior = logs.find("report", reportId);
            if (prior.userId() != penalty.userId() || prior.requestedDelta() != -penalty.deduction() || !prior.reasonType().equals(penalty.reasonType()))
                throw BusinessException.conflict("PENALTY_CONFLICT", "该举报已经按其他裁决计分");
            return CreditSummary.of(penalty.userId(), before);
        }
        accounts.saveScore(penalty.userId(), balance);
        return CreditSummary.of(penalty.userId(), balance);
    }

    @Transactional
    public CreditSummary hideReview(long adminId, long reviewId, String reason) {
        Validation.id(adminId); Validation.id(reviewId);
        String text = Validation.text(reason, 500);
        if (text.isBlank()) throw BusinessException.invalid("请填写隐藏恶意评价的核查原因");
        var review = reviews.require(reviewId);
        int before = accounts.lockScore(review.toUserId());
        var now = LocalDateTime.now(clock);
        if (!reviews.hide(reviewId, now)) return CreditSummary.of(review.toUserId(), before);
        logs.voidReview(reviewId, now);
        int balance = 100;
        for (var log : logs.activeEvents(review.toUserId())) balance = clamp(balance + log.requestedDelta());
        logs.append(review.toUserId(), balance - before, balance, 0, "review_hidden_recalc", "hide", reviewId, now);
        accounts.saveScore(review.toUserId(), balance);
        governance.auditReviewHidden(adminId, reviewId, text, now);
        return CreditSummary.of(review.toUserId(), balance);
    }
}
