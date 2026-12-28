package com.campusmarket.m08admin;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.ItemAdminQueryPort;
import com.campusmarket.m02item.service.ItemAuditPort;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import com.campusmarket.m07report.entity.Report;
import com.campusmarket.m07report.service.ReportQueue;
import com.campusmarket.m08admin.controller.*;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m08admin.service.*;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminReportDetailTest {
    CurrentUserService identity = mock(CurrentUserService.class);
    AdminActorResolver actors = mock(AdminActorResolver.class);
    ReportQueue reports = mock(ReportQueue.class);
    UserDirectoryService users = mock(UserDirectoryService.class);
    OrderModuleCollaborationService orders = mock(OrderModuleCollaborationService.class);
    AuditLogRepository audit = mock(AuditLogRepository.class);
    MockMvc mvc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepare() {
        ObjectProvider<OrderModuleCollaborationService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(orders);
        var service = new AdminDashboardService(actors, mock(ItemAdminQueryPort.class), mock(ItemAuditPort.class),
                reports, users, mock(CategoryService.class), audit, provider);
        mvc = MockMvcBuilders.standaloneSetup(new AdminDashboardController(service, mock(ReportDecisionService.class)))
                .addInterceptors(new AdminAccessInterceptor(identity))
                .setControllerAdvice(new AdminDashboardExceptionHandler()).build();
    }

    private Report report(String type, Long orderId, String status) {
        var time = LocalDateTime.of(2026, 12, 24, 10, 0);
        return new Report(7, 12, type, 15, orderId, "false_information", "完整举报说明\n第二行", status,
                "processed".equals(status) ? "force_off_shelf_item; 图文不符" : null, time, time);
    }

    @Test
    void processedReportStillHasFullDetailsAndOrderFactsWithoutWriting() throws Exception {
        when(reports.find(7)).thenReturn(report("item", 21L, "processed"));
        when(orders.findOrderFact(21)).thenReturn(Optional.of(new OrderModuleCollaborationService.OrderFact(
                21, 15, OrderStatus.PENDING_TRADE, 12, 13, null)));
        when(orders.findOrderModerationEvidence(21)).thenReturn(Optional.of(
                new OrderModuleCollaborationService.OrderModerationEvidence(21, "成交时教材",
                        new java.math.BigDecimal("12.00"), "/uploads/cover.jpg",
                        LocalDateTime.of(2026, 12, 25, 10, 0), "图书馆")));
        mvc.perform(get("/api/v1/admin/reports/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.report.description").value("完整举报说明\n第二行"))
                .andExpect(jsonPath("$.data.report.status").value("upheld"))
                .andExpect(jsonPath("$.data.report.resolution").value("force_off_shelf_item; 图文不符"))
                .andExpect(jsonPath("$.data.linkedOrder.itemId").value(15))
                .andExpect(jsonPath("$.data.linkedOrder.buyerId").value(12))
                .andExpect(jsonPath("$.data.orderEvidence.itemTitleSnapshot").value("成交时教材"))
                .andExpect(jsonPath("$.data.orderEvidence.appointPlace").value("图书馆"));
        verifyNoInteractions(audit);
        verify(reports, never()).resolve(anyLong(), anyString(), anyString());
    }

    @Test
    void userReportShowsAccountAndMissingOrderDoesNotHideReport() throws Exception {
        when(reports.find(7)).thenReturn(report("user", 21L, "pending"));
        when(users.find(15)).thenReturn(new UserDirectoryService.User(15, "被举报用户", null, "active"));
        when(orders.findOrderFact(21)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/admin/reports/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.targetUser.nickname").value("被举报用户"))
                .andExpect(jsonPath("$.data.linkedOrder").doesNotExist());
    }

    @Test
    void orderTargetUsesTargetIdWhenLinkedOrderIsAbsent() throws Exception {
        when(reports.find(7)).thenReturn(report("order", null, "rejected"));
        when(orders.findOrderFact(15)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/admin/reports/7")).andExpect(status().isOk());
        verify(orders).findOrderFact(15);
    }

    @Test
    void invalidOrMissingReportHasExplicitResponse() throws Exception {
        mvc.perform(get("/api/v1/admin/reports/0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/reports/999"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("REPORT_NOT_FOUND"));
    }

    @Test
    void anonymousAndNonAdminCannotReadReport() throws Exception {
        for (int status : new int[] {401, 403}) {
            doThrow(new M01Exception(status, "FORBIDDEN", "无权限")).when(identity).requireAdmin();
            mvc.perform(get("/api/v1/admin/reports/7")).andExpect(status().is(status));
        }
        verifyNoInteractions(reports, users, orders);
    }
}
