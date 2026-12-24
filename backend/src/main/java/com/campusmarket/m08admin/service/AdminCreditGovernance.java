package com.campusmarket.m08admin.service;

import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import com.campusmarket.m09credit.service.ReportCreditRule;
import com.campusmarket.m07report.service.ReportQueue;
import com.campusmarket.m02item.service.ItemTradePort;
import com.campusmarket.m06review.service.OrderPort;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AdminCreditGovernance implements CreditGovernancePort {
    private final AdminActorResolver actors;
    private final AuditLogRepository audit;
    private final ReportQueue reports;
    private final ItemTradePort items;
    private final OrderPort orders;

    public AdminCreditGovernance(AdminActorResolver actors, AuditLogRepository audit,
                                 ReportQueue reports, ItemTradePort items, OrderPort orders) {
        this.actors = actors;
        this.audit = audit;
        this.reports = reports;
        this.items = items;
        this.orders = orders;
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
        var report = reports.lock(reportId);
        if (report == null) throw new AdminApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "举报不存在");
        if (!"processed".equals(report.status()))
            throw new AdminApiException(HttpStatus.CONFLICT, "REPORT_STATE_CONFLICT", "仅成立的举报可以扣分");
        long recipient = switch (report.targetType()) {
            case "user" -> report.targetId();
            case "item" -> {
                var item = items.lockById(report.targetId());
                if (item == null) throw new AdminApiException(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "商品不存在");
                yield item.sellerId();
            }
            case "order" -> {
                var order = orders.lock(report.targetId());
                if (!order.involves(report.reporterId()))
                    throw new AdminApiException(HttpStatus.CONFLICT, "REPORT_TARGET_INVALID", "举报人不属于该订单");
                yield order.recipient(report.reporterId());
            }
            default -> throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "举报对象类型不支持");
        };
        var rule = ReportCreditRule.of(report.reason());
        return new ConfirmedPenalty(recipient, rule.reasonType(), rule.deduction());
    }
}
