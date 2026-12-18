package com.campusmarket.integration.abcd.support;

/** Authentication is supplied by A; A's security chain also enforces CSRF. */
@FunctionalInterface
public interface ActorPort {
    long requireUser(jakarta.servlet.http.HttpServletRequest request);
}
