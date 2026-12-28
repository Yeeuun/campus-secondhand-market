package com.campusmarket.m10audit;

import java.time.LocalDateTime;

public record AiAuditRecord(long id, String targetType, long targetId, String riskLevel,
                            String riskPoints, String summary, String suggestion, String status,
                            LocalDateTime createdAt, Long reviewedBy, String reviewDecision) {}
