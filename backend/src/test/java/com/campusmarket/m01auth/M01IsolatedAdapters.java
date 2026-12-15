package com.campusmarket.m01auth;

import com.campusmarket.m01auth.service.ProfileQueries;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Keeps M01-only H2 fixtures independent of B/D tables while retaining real upload validation. */
@TestConfiguration
class M01IsolatedAdapters {
    @Bean @Primary
    ProfileQueries.Items m01IsolatedItems() {
        return new ProfileQueries.Items() {
            @Override public ProfileQueries.Section findOnSale(long userId) { return ProfileQueries.Section.disconnected(); }
            @Override public ProfileQueries.Section findSold(long userId) { return ProfileQueries.Section.disconnected(); }
        };
    }

    @Bean @Primary
    ProfileQueries.Reviews m01IsolatedReviews() {
        return userId -> ProfileQueries.Section.disconnected();
    }
}
