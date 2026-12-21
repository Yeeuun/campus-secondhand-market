package com.campusmarket.m08admin.service;

import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AdminCreditGovernance implements CreditGovernancePort {
    private final AdminActorResolver actors;
    private final AuditLogRepository audit;

    public AdminCreditGovernance(AdminActorResolver actors, AuditLogRepository audit) {
        this.actors = actors;
        this.audit = audit;
    }

    @Override
    public long requireAdmin(HttpServletRequest request) {
        return actors.requireAdminId();
    }

    @Override
    public void auditReviewHidden(long adminId, long reviewId, String reason, LocalDateTime now) {
        audit.append(adminId, "review", reviewId, "REVIEW_HIDDEN", AdminDashboardService.normalizeReason(reason));
    }

    @Override
    public ConfirmedPenalty lockConfirmedPenalty(long reportId) {
        throw new AdminApiException(HttpStatus.SERVICE_UNAVAILABLE, "CREDIT_PENALTY_NOT_CONFIGURED",
                "举报扣分规则尚未配置");
    }
}
