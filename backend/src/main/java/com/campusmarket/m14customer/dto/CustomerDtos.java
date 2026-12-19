package com.campusmarket.m14customer.dto;

import java.util.List;

public final class CustomerDtos {
    private CustomerDtos() {}
    public record Turn(String question, String answer) {
        public Turn(String question) { this(question, null); }
    }
    public record Question(Long itemId, String question, Long conversationId, String scene, List<Turn> history) {
        public Question(Long itemId, String question, Long conversationId, String scene) {
            this(itemId, question, conversationId, scene, null);
        }
        public Question(Long itemId, String question, Long conversationId) {
            this(itemId, question, conversationId, null);
        }
    }
    public record SummaryRequest(Long conversationId) {}
    public record Source(String id, String label) {}
    public record Answer(Long itemId, String answer, List<Source> sources, String disclaimer,
                         boolean needsHuman, boolean degraded, String reason, String guidance, Long retryAfterSeconds) {
        public Answer(Long itemId, String answer, List<Source> sources, String disclaimer,
                      boolean needsHuman, boolean degraded, String reason, String guidance) {
            this(itemId, answer, sources, disclaimer, needsHuman, degraded, reason, guidance, null);
        }
        public Answer(Long itemId, String answer, List<Source> sources, String disclaimer,
                      boolean needsHuman, boolean degraded, String reason) {
            this(itemId, answer, sources, disclaimer, needsHuman, degraded, reason, null);
        }
    }
    public record Status(boolean available, String gatewayState, boolean summaryEligible, boolean userRateLimited, Long retryAfterSeconds) {
        public Status(boolean available, String gatewayState, boolean summaryEligible, boolean userRateLimited) {
            this(available, gatewayState, summaryEligible, userRateLimited, null);
        }
    }
    public enum Agreement { CONFIRMED, UNCONFIRMED, NOT_MENTIONED, CONFLICT }
    public record AgreementField(Agreement status, String value) {}
    public record Summary(long conversationId, AgreementField price, AgreementField appointmentTime,
                          AgreementField meetingPlace, String summary, boolean truncated,
                          boolean degraded, String reason, Long retryAfterSeconds) {
        public Summary(long conversationId, AgreementField price, AgreementField appointmentTime,
                       AgreementField meetingPlace, String summary, boolean truncated, boolean degraded, String reason) {
            this(conversationId, price, appointmentTime, meetingPlace, summary, truncated, degraded, reason, null);
        }
    }
}
