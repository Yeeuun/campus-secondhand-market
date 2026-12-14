package com.campusmarket.m01auth.dto;

import com.campusmarket.m01auth.entity.Account;
import java.time.Instant;

/** Public profile: excludes identity, account status and email. */
public record Profile(long userId, String nickname, String avatarUrl, Instant registeredAt, String bio) {
    public static Profile from(Account user) {
        return new Profile(user.id(), user.nickname(), user.avatarUrl(), user.registeredAt(), user.bio());
    }
}
