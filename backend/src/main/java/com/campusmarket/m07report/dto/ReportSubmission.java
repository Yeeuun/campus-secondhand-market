package com.campusmarket.m07report.dto;

import com.campusmarket.m07report.entity.Report;
import java.time.LocalDateTime;

/** Keeps existing response fields and adds the server's deduplication result. */
public record ReportSubmission(long id,long reporterId,String targetType,long targetId,Long orderId,
        String reason,String description,String status,String resolution,LocalDateTime createdAt,
        LocalDateTime updatedAt,boolean duplicate) {
    public static ReportSubmission of(Report r,boolean duplicate) {
        return new ReportSubmission(r.id(),r.reporterId(),r.targetType(),r.targetId(),r.orderId(),r.reason(),
                r.description(),r.status(),r.resolution(),r.createdAt(),r.updatedAt(),duplicate);
    }
}
