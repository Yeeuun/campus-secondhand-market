package com.campusmarket.m02item.dto;

/** 发布 / 编辑后的返回结果。 */
public record ItemSaveResult(Long id, String status, String auditStatus) {
}
