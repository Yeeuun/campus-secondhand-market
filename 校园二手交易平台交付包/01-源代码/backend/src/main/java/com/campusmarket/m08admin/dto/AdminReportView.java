package com.campusmarket.m08admin.dto;

public record AdminReportView(long id, String targetType, long targetId, String target,
                              String reporter, String reason, String description, Long linkedOrderId,
                              String status, String resolution, String createdAt) {}
