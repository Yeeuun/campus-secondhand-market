package com.campusmarket.m02item.dto;

import java.math.BigDecimal;
import java.util.List;

/** M12 发布辅助响应：文案建议 + 校内参考价区间（无真实模型时也可由本地历史成交计算）。 */
public record ItemAssistResponse(
        String source,
        boolean aiAvailable,
        String conditionTerm,
        String titleSuggestion,
        String descriptionSuggestion,
        List<String> tips,
        BigDecimal referencePriceMin,
        BigDecimal referencePriceMax,
        Integer priceSampleCount,
        String priceBasis,
        String notice) {

    /** 兼容旧调用：不携带提示语。 */
    public ItemAssistResponse(String source, boolean aiAvailable, String conditionTerm,
                              String titleSuggestion, String descriptionSuggestion, List<String> tips,
                              BigDecimal referencePriceMin, BigDecimal referencePriceMax,
                              Integer priceSampleCount, String priceBasis) {
        this(source, aiAvailable, conditionTerm, titleSuggestion, descriptionSuggestion, tips,
                referencePriceMin, referencePriceMax, priceSampleCount, priceBasis, null);
    }

    /** 兼容旧调用：不携带参考价与提示语。 */
    public ItemAssistResponse(String source, boolean aiAvailable, String conditionTerm,
                              String titleSuggestion, String descriptionSuggestion, List<String> tips) {
        this(source, aiAvailable, conditionTerm, titleSuggestion, descriptionSuggestion, tips,
                null, null, null, null, null);
    }
}