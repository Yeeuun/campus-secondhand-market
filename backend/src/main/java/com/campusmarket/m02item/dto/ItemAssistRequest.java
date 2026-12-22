package com.campusmarket.m02item.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

/** M12 发布辅助入参：可选附带 1~9 张已上传图片 URL，无视觉模型时由本地规则降级。 */
public record ItemAssistRequest(
        @Size(max = 40, message = "标题不得超过 40 个字符")
        String title,
        @Size(max = 2000, message = "描述不得超过 2000 字")
        String description,
        Integer condition,
        Long categoryId,
        @Size(max = 9, message = "最多上传 9 张图片")
        List<String> imageUrls) {

    /** 兼容旧调用：不带图片。 */
    public ItemAssistRequest(String title, String description, Integer condition, Long categoryId) {
        this(title, description, condition, categoryId, null);
    }
}