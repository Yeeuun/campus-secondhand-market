package com.campusmarket.m01auth.dto;

import com.campusmarket.m01auth.entity.Account;
import java.time.Instant;

/** Deliberately identical safe fields for self and public profile. */
public record Profile(long userId, String nickname, String avatarUrl, Instant registeredAt) {
    public static Profile from(Account user) {
        return new Profile(user.id(), user.nickname(), user.avatarUrl(), user.registeredAt());
    }
}
