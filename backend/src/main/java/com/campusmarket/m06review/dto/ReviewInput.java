package com.campusmarket.m06review.dto;


public record ReviewInput(Long orderId, String level, String content, java.util.List<String> images) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void rejectUnknown(String name, Object value) { throw com.campusmarket.integration.abcd.support.BusinessException.invalid("请求含未约定字段：" + name); }
}
