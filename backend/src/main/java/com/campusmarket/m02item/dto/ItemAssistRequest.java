package com.campusmarket.m02item.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * M12 发布辅助入参：用户在发布页已填写的标题、描述、成色与分类。
 * 全部字段选填；服务只做建议，不自动发布或修改数据。
 */
public record ItemAssistRequest(
        @Size(max = 40, message = "标题不得超过 40 字") String title,
        @Size(max = 1000, message = "描述不得超过 1000 字") String description,
        @Min(value = 1, message = "成色取值为 1~4") @Max(value = 4, message = "成色取值为 1~4") Integer condition,
        Long categoryId) {
}