package com.campusmarket.m08admin.dto;

import java.time.LocalDateTime;

public record AuditLogView(
        Long id,
        Long actorId,
        String actor,
        String action,
        String targetType,
        Long targetId,
        String target,
        String reason,
        String detailJson,
        LocalDateTime time) {
}
