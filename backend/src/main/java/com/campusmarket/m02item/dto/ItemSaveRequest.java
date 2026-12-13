package com.campusmarket.m02item.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** 商品发布 / 编辑入参，字段规范对齐 SRS V1.0 §4.2.2。 */
public record ItemSaveRequest(
        @NotBlank(message = "标题不能为空")
        @Size(min = 2, max = 40, message = "标题需 2 至 40 个字符")
        String title,

        @NotNull(message = "分类不能为空")
        Long categoryId,

        @NotNull(message = "价格不能为空")
        @DecimalMin(value = "0.00", message = "价格不得小于 0")
        @DecimalMax(value = "99999.99", message = "价格不得超过 99999.99")
        @Digits(integer = 5, fraction = 2, message = "价格最多两位小数")
        BigDecimal price,

        @NotNull(message = "成色不能为空")
        @Min(value = 1, message = "成色取值为 1~4")
        @Max(value = 4, message = "成色取值为 1~4")
        Integer condition,

        @Size(max = 1000, message = "描述不得超过 1000 字")
        String description,

        @NotEmpty(message = "至少上传 1 张图片")
        @Size(max = 9, message = "最多上传 9 张图片")
        List<String> imageUrls) {
}
