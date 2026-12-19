package com.campusmarket.m02item.dto;

import java.util.List;

/**
 * M12 发布辅助结果。
 *
 * @param source                "ai" 表示由已配置的模型生成，"local" 表示本地规则兜底
 * @param aiAvailable           请求时 AI 网关是否处于可用状态
 * @param conditionTerm         成色术语全称，如“轻微使用痕迹”
 * @param titleSuggestion       建议标题（≤40 字，可能为空，由用户手工填写）
 * @param descriptionSuggestion 建议描述（≤1000 字）
 * @param tips                  填写提示，最多 4 条
 */
public record ItemAssistResponse(
        String source,
        boolean aiAvailable,
        String conditionTerm,
        String titleSuggestion,
        String descriptionSuggestion,
        List<String> tips) {
}