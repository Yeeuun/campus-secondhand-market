package com.campusmarket.common.ai;

public record AiResponse(String modelId, String text) {
    @Override public String toString() { return "AiResponse[redacted]"; }
}
