package com.campusmarket.m09credit.service;

import com.campusmarket.integration.abcd.support.BusinessException;

/** SRS V2.7: the stored report category determines the penalty, never a request amount. */
public record ReportCreditRule(String reasonType, int deduction) {
    public static ReportCreditRule of(String category) {
        if (category == null) throw BusinessException.invalid("请选择有效举报原因");
        return switch (category) {
            case "no_show" -> new ReportCreditRule("no_show_penalty", 10);
            case "offsite_fraud" -> new ReportCreditRule("violation_penalty", 20);
            case "false_information", "prohibited_item", "harassment", "trade_dispute", "other" ->
                new ReportCreditRule("violation_penalty", 10);
            default -> throw BusinessException.invalid("请选择有效举报原因");
        };
    }
}
