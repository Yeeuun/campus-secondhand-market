package com.campusmarket.m08admin.dto;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m04order.service.OrderModuleCollaborationService.OrderFact;
import com.campusmarket.m04order.service.OrderModuleCollaborationService.OrderModerationEvidence;

public record AdminReportDetail(AdminReportView report, UserDirectoryService.User targetUser,
                                OrderFact linkedOrder, OrderModerationEvidence orderEvidence) {}
