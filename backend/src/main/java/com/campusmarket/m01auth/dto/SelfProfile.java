package com.campusmarket.m01auth.dto;

import com.campusmarket.m01auth.entity.Account;
import java.time.Instant;

/** Self only: public profiles must use Profile. */
public record SelfProfile(long userId, String nickname, String avatarUrl, Instant registeredAt, String role, String status, String bio) {
    public static SelfProfile from(Account user) {
        return new SelfProfile(user.id(),user.nickname(),user.avatarUrl(),user.registeredAt(),user.role(),user.status(),user.bio());
    }
}
