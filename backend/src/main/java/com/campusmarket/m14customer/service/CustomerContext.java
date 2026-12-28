package com.campusmarket.m14customer.service;

import java.math.BigDecimal;
import java.util.List;

/** Authorized, minimized facts. Implementations must enforce the owning modules' visibility rules. */
public interface CustomerContext {
    record Item(long id, String title, BigDecimal price, Integer condition, String description, String status,
                List<String> privateNames) {
        public Item(long id, String title, BigDecimal price, Integer condition, String description, String status) {
            this(id, title, price, condition, description, status, List.of());
        }
        @Override public String toString() { return "Item[redacted]"; }
    }
    record Message(boolean buyer, String text) {
        @Override public String toString() { return "Message[redacted]"; }
    }
    record Conversation(long id, Long itemId, boolean eligible, boolean truncated,
                        List<Message> recent, List<String> privateNames) {
        @Override public String toString() { return "Conversation[redacted]"; }
    }
    enum Read { IDENTITY, ELIGIBILITY, SUMMARY }
    Item publicItem(long itemId, long actor);
    Conversation conversation(long id, long actor, Read read);
}
