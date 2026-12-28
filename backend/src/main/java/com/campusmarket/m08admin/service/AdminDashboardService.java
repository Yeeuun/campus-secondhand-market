package com.campusmarket.m08admin.service;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.ItemAdminQueryPort;
import com.campusmarket.m02item.service.ItemAuditPort;
import com.campusmarket.m07report.entity.Report;
import com.campusmarket.m07report.service.ReportQueue;
import com.campusmarket.m08admin.dto.AdminItemView;
import com.campusmarket.m08admin.dto.AdminReportView;
import com.campusmarket.m08admin.dto.AdminReportDetail;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import org.springframework.beans.factory.ObjectProvider;
import com.campusmarket.m08admin.dto.AdminSummary;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminDashboardService {
    private final AdminActorResolver actors;
    private final ItemAdminQueryPort items;
    private final ItemAuditPort itemAudit;
    private final ReportQueue reports;
    private final UserDirectoryService users;
    private final CategoryService categories;
    private final AuditLogRepository audit;
    private final ObjectProvider<OrderModuleCollaborationService> orders;

    public AdminDashboardService(AdminActorResolver actors, ItemAdminQueryPort items, ItemAuditPort itemAudit,
                                 ReportQueue reports, UserDirectoryService users, CategoryService categories,
                                 AuditLogRepository audit, ObjectProvider<OrderModuleCollaborationService> orders) {
        this.actors = actors;
        this.items = items;
        this.itemAudit = itemAudit;
        this.reports = reports;
        this.users = users;
        this.categories = categories;
        this.audit = audit;
        this.orders = orders;
    }

    public AdminSummary summary() {
        return new AdminSummary(
                items.listForAdminAudit().stream().filter(item -> "pending".equals(item.auditStatus())).count(),
                reports.all().stream().filter(report -> "pending".equals(report.status())).count(),
                categories.listCategories().stream().filter(category -> category.enabled()).count(),
                users.listForAdmin().stream().filter(user -> "banned".equals(user.status())).count());
    }

    public List<AdminItemView> listItems() {
        return items.listForAdminAudit().stream().map(item -> {
            var seller = users.find(item.sellerId());
            return new AdminItemView(item.id(), item.title(), item.categoryId(),
                    seller == null ? "用户 #" + item.sellerId() : seller.nickname(), item.price(),
                    item.status(), item.auditStatus(), item.createdAt().toString().replace('T', ' '),
                    item.description(), items.findAdminCoverUrl(item.id()));
        }).toList();
    }

    public List<AdminReportView> listReports() {
        return reports.all().stream().map(this::view).toList();
    }

    public AdminReportDetail reportDetail(long reportId) {
        actors.requireAdminId();
        if (reportId < 1) throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "举报 ID 不合法");
        Report report = reports.find(reportId);
        if (report == null) throw new AdminApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "举报不存在");
        Long orderId = "order".equals(report.targetType()) ? Long.valueOf(report.targetId()) : report.orderId();
        var orderService = orders.getIfAvailable();
        var order = orderId == null || orderService == null ? null : orderService.findOrderFact(orderId).orElse(null);
        return new AdminReportDetail(view(report),
                "user".equals(report.targetType()) ? users.find(report.targetId()) : null, order,
                orderId == null || orderService == null ? null
                        : orderService.findOrderModerationEvidence(orderId).orElse(null));
    }

    public AdminReportView view(Report report) {
        var reporter = users.find(report.reporterId());
        String targetName = switch (report.targetType()) {
            case "item" -> "商品";
            case "user" -> "用户";
            case "order" -> "订单";
            default -> report.targetType();
        };
        return new AdminReportView(report.id(), report.targetType(), report.targetId(),
                targetName + " #" + report.targetId(),
                reporter == null ? "用户 #" + report.reporterId() : reporter.nickname(),
                report.reason(), report.description(), report.orderId(),
                "processed".equals(report.status()) ? "upheld" : report.status(), report.resolution(),
                report.createdAt().toString().replace('T', ' '));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminItemView reviewItem(long itemId, String decision, String reason) {
        long actorId = actors.requireAdminId();
        String normalized = normalizeReason(reason);
        if (itemId < 1 || !"approve".equals(decision) && !"force_off_shelf".equals(decision)) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "商品 ID 或审核结果不合法");
        }
        if ("approve".equals(decision)) {
            itemAudit.approve(itemId, actorId);
        } else {
            itemAudit.reject(itemId, actorId, normalized);
        }
        audit.append(actorId, "item", itemId,
                "approve".equals(decision) ? "ITEM_APPROVED" : "ITEM_FORCE_OFF_SHELF", normalized);
        return listItems().stream().filter(item -> item.id() == itemId).findFirst().orElseThrow();
    }

    static String normalizeReason(String reason) {
        if (reason == null || reason.trim().isEmpty() || reason.trim().length() > 200) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "处置理由须为 1 至 200 字符");
        }
        return reason.trim();
    }
}
