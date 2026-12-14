package com.campusmarket.m01auth.service;

import java.util.List;

/** Optional adapters implemented by B/D; A never reads their tables. */
public final class ProfileQueries {
    private ProfileQueries() { }
    public record Section(String status, List<?> items) {
        public static Section disconnected() { return new Section("NOT_INTEGRATED",List.of()); }
    }
    public interface Items { Section findOnSale(long userId); Section findSold(long userId); }
    public interface Reviews { Section findReceived(long userId); }
}
