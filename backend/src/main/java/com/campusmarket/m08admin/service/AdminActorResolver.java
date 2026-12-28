package com.campusmarket.m08admin.service;

import com.campusmarket.m01auth.service.CurrentUserService;
import org.springframework.stereotype.Component;

/** Resolves the audit actor from M01's authenticated server-side identity. */
@Component
public class AdminActorResolver {
    private final CurrentUserService currentUserService;

    public AdminActorResolver(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    public long requireAdminId() {
        return currentUserService.requireAdmin().userId();
    }
}
