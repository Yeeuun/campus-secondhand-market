package com.campusmarket.common.security;


/** Implement in M01 using its Session, account status and CSRF services. */
public interface ActorPort {
    long requireUser(jakarta.servlet.http.HttpServletRequest request);
    void requireCsrf(jakarta.servlet.http.HttpServletRequest request);
}
