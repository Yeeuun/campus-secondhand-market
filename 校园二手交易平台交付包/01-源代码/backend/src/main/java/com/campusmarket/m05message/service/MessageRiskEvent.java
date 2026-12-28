package com.campusmarket.m05message.service;

/** Internal handoff. Consumers must process only after commit and use sourceKey for deduplication. */
public record MessageRiskEvent(long conversationId, String sourceKey, String redactedContext) {
    public static String sourceKey(long conversationId, long messageId) {
        if (conversationId <= 0 || messageId <= 0) throw new IllegalArgumentException("Invalid risk source");
        return "m05:" + conversationId + ":" + messageId;
    }
}
