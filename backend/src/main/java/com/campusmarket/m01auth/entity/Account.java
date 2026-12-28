package com.campusmarket.m01auth.entity;

import java.time.Instant;

public record Account(long id, String email, String nickname, String avatarUrl, String role,
                      String status, Instant registeredAt, String bio) { }
