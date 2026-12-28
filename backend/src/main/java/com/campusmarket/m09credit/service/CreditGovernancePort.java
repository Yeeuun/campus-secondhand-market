package com.campusmarket.m09credit.service;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;

/** M08 adapter: authorization uses server-side roles; audit joins the current transaction.
 * lockConfirmedPenalty locks an effective report adjudication and derives recipient and weight
 * from authoritative M07/M08/M02/M04 services, never from a browser-supplied user/amount.
 */
public interface CreditGovernancePort {
    long requireAdmin(HttpServletRequest request);
    void auditReviewHidden(long adminId, long reviewId, String reason, LocalDateTime now);
    ConfirmedPenalty lockConfirmedPenalty(long reportId);
    record ConfirmedPenalty(long userId, String reasonType, int deduction) {}
}
