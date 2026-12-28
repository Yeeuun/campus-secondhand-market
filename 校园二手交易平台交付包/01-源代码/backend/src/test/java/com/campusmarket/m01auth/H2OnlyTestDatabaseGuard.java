package com.campusmarket.m01auth;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** These suites reset their synthetic data; reject real databases before SQL initialization. */
final class H2OnlyTestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String url = context.getEnvironment().getProperty("spring.datasource.url", "");
        if (!url.startsWith("jdbc:h2:mem:")) {
            throw new IllegalStateException("This test suite requires an isolated H2 memory database; do not point it at MySQL");
        }
    }
}
