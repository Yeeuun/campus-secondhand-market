package com.campusmarket.m07report.dto;


public record ReportInput(String targetType, Long targetId, Long orderId, String reason, String description) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void rejectUnknown(String name, Object value) { throw com.campusmarket.integration.abcd.support.BusinessException.invalid("请求含未约定字段：" + name); }
}
