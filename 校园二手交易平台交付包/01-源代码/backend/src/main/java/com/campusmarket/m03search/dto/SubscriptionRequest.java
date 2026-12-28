package com.campusmarket.m03search.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * 关键词订阅新增 / 更新入参。
 *
 * @param keyword    订阅关键词，去除首尾空白后 1~30 字
 * @param categoryId 可选分类过滤；为 null 表示不限分类
 * @param maxPrice   可选最高价过滤（含）；为 null 表示不限价格
 * @param enabled    是否启用；新增时为 null 按 true 处理，更新时为 null 保持原值
 */
public record SubscriptionRequest(
        @NotBlank(message = "关键词不能为空")
        @Size(max = 30, message = "关键词不得超过 30 个字符")
        String keyword,

        @Positive(message = "分类 ID 必须为正整数")
        Long categoryId,

        @DecimalMin(value = "0.00", message = "最高价不得小于 0")
        @DecimalMax(value = "99999.99", message = "最高价不得超过 99999.99")
        @Digits(integer = 5, fraction = 2, message = "最高价最多两位小数")
        BigDecimal maxPrice,

        Boolean enabled) {
}