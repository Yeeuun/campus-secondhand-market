package com.campusmarket.common.ai;

import java.util.List;

/** Content is supplied by the caller after authorization and privacy filtering. */
public record AiRequest(List<Message> messages, boolean jsonOutput) {
    public AiRequest { messages = messages == null ? List.of() : List.copyOf(messages); }
    public AiRequest(List<Message> messages) { this(messages, false); }
    @Override public String toString() { return "AiRequest[redacted]"; }

    public enum Role { SYSTEM, USER, ASSISTANT }

    public record Message(Role role, List<Part> parts) {
        public Message { parts = parts == null ? List.of() : List.copyOf(parts); }
        public static Message text(Role role, String text) { return new Message(role, List.of(new Text(text))); }
        @Override public String toString() { return "AiMessage[redacted]"; }
    }

    public sealed interface Part permits Text, Image {}
    public record Text(String value) implements Part {
        @Override public String toString() { return "Text[redacted]"; }
    }
    /** HTTPS image URL or a base64 PNG/JPEG data URI. */
    public record Image(String url) implements Part {
        @Override public String toString() { return "Image[redacted]"; }
    }
}
