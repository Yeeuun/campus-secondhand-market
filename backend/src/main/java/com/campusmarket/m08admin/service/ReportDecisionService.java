package com.campusmarket.m08admin.service;

import com.campusmarket.m02item.service.ItemGovernancePort;
import com.campusmarket.m07report.entity.Report;
import com.campusmarket.m07report.service.ReportQueue;
import com.campusmarket.m08admin.dto.AdminReportView;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m09credit.service.CreditService;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ReportDecisionService {
    private final AdminActorResolver actors;
    private final ReportQueue reports;
    private final ItemGovernancePort items;
    private final OrderAdminService orders;
    private final UserBanService bans;
    private final AuditLogRepository audit;
    private final AdminDashboardService dashboard;
    private final TransactionTemplate transaction;
    private final CreditService credit;

    public ReportDecisionService(AdminActorResolver actors, ReportQueue reports, ItemGovernancePort items,
                                 OrderAdminService orders, UserBanService bans, AuditLogRepository audit,
                                 AdminDashboardService dashboard, PlatformTransactionManager manager,
                                 CreditService credit) {
        this.actors = actors;
        this.reports = reports;
        this.items = items;
        this.orders = orders;
        this.bans = bans;
        this.audit = audit;
        this.dashboard = dashboard;
        this.credit = credit;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public AdminReportView resolve(long reportId, String decision, String action, String reason) {
        long actorId = actors.requireAdminId();
        if (reportId < 1 || decision == null || action == null) throw invalidAction();
        String normalized = AdminDashboardService.normalizeReason(reason);
        Report report = reports.find(reportId);
        if (report == null) throw new AdminApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "举报不存在");
        if (!"pending".equals(report.status())) {
            throw new AdminApiException(HttpStatus.CONFLICT, "REPORT_STATE_CONFLICT", "举报已处理，请刷新后重试");
        }
        if ("reject".equals(decision) && "none".equals(action)) {
            return dashboard.view(transaction.execute(status -> finish(report, actorId, "rejected", "举报不成立；" + normalized, normalized)));
        }
        if (!"uphold".equals(decision)) throw invalidAction();
        validateAction(report, action);
        String resolution = action + "；" + normalized;
        if ("suspend_user".equals(action)) {
            var result = new AtomicReference<Report>();
            bans.banWithCompletion(report.targetId(), normalized,
                    () -> result.set(finish(report, actorId, "processed", resolution, normalized)));
            return dashboard.view(result.get());
        }
        return dashboard.view(transaction.execute(status -> {
            if ("force_off_shelf_item".equals(action)) {
                items.forceOffShelf(report.targetId(), actorId, normalized);
            } else {
                long orderId = "order".equals(report.targetType()) ? report.targetId() : report.orderId();
                orders.cancel(orderId, normalized);
            }
            return finish(report, actorId, "processed", resolution, normalized);
        }));
    }

    private Report finish(Report report, long actorId, String status, String resolution, String reason) {
        Report result = reports.resolve(report.id(), status, resolution);
        if ("processed".equals(status)) credit.applyReportPenalty(result.id());
        audit.append(actorId, "report", report.id(), "processed".equals(status) ? "REPORT_UPHELD" : "REPORT_REJECTED", reason);
        return result;
    }

    private static void validateAction(Report report, String action) {
        boolean valid = switch (action) {
            case "force_off_shelf_item" -> "item".equals(report.targetType());
            case "suspend_user" -> "user".equals(report.targetType());
            case "cancel_order" -> "order".equals(report.targetType()) || report.orderId() != null;
            default -> false;
        };
        if (!valid) throw invalidAction();
    }

    private static AdminApiException invalidAction() {
        return new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "举报处置动作与对象不匹配");
    }
}
