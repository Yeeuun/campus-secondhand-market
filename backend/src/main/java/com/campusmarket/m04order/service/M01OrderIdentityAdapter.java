package com.campusmarket.m04order.service;
import com.campusmarket.m01auth.service.CurrentUserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class M01OrderIdentityAdapter implements OrderIdentityPort {
    private final CurrentUserService current;
    public M01OrderIdentityAdapter(CurrentUserService current) { this.current = current; }
    public Long currentUserId() { return current.requireCurrentUserId(); }
    public void requireActiveAccount(long userId) { current.requireActive(userId); }
}
