package com.campusmarket.m11wanted;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** 求购帖发布与编辑入参，字段长度与 V014 wanted_post 表结构一致。 */
public record WantedPostRequest(
        @NotBlank(message = "标题不能为空")
        @Size(min = 2, max = 40, message = "标题需 2 至 40 个字符")
        String title,

        @NotNull(message = "分类不能为空")
        @Positive(message = "分类 ID 必须为正整数")
        Long categoryId,

        @NotNull(message = "预算价格不能为空")
        @DecimalMin(value = "0.00", message = "预算价格不得小于 0")
        @DecimalMax(value = "9999999999.99", message = "预算价格超出允许范围")
        @Digits(integer = 10, fraction = 2, message = "预算价格最多两位小数")
        BigDecimal maxPrice,

        @NotBlank(message = "求购描述不能为空")
        @Size(max = 2000, message = "求购描述不得超过 2000 字")
        String description,

        @Min(value = 1, message = "成色期望取值为 1~4")
        @Max(value = 4, message = "成色期望取值为 1~4")
        Integer conditionExpectation) {

    /** 兼容旧调用：未填写成色期望时按不限成色处理。 */
    public WantedPostRequest(String title, Long categoryId, BigDecimal maxPrice, String description) {
        this(title, categoryId, maxPrice, description, null);
    }
}