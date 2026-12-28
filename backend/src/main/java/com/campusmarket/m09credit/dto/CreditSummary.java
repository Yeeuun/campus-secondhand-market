package com.campusmarket.m09credit.dto;

public record CreditSummary(long userId, int score, String label, boolean lowCredit, String warning) {
    public static CreditSummary of(long userId, int score) {
        return new CreditSummary(userId, score, score >= 100 ? "信用极好" : score >= 60 ? "信用良好" : "信用待观察",
            score < 60, score < 60 ? "该用户近期信用偏低，请核实后再面交" : "");
    }
}
