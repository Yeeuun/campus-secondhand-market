package com.campusmarket.integration.ab;

import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.service.AccountStatusPort;
import org.springframework.stereotype.Component;

/** Reads live M01 account status for B; repository failures intentionally propagate. */
@Component
public class M01AccountStatusAdapter implements AccountStatusPort {
    private final UserDirectoryService users;

    public M01AccountStatusAdapter(UserDirectoryService users) { this.users = users; }

    @Override
    public boolean isActive(Long userId) {
        if (userId == null || userId < 1) return false;
        var user = users.find(userId);
        return user != null && "active".equals(user.status());
    }
}
