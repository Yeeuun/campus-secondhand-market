package com.campusmarket.m01auth;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class H2OnlyTestDatabaseGuardTest {
    @Test void allowsIsolatedMemoryDatabase() {
        try (var context = new GenericApplicationContext()) {
            context.setEnvironment(new MockEnvironment().withProperty("spring.datasource.url", "jdbc:h2:mem:guard"));
            assertThatCode(() -> new H2OnlyTestDatabaseGuard().initialize(context)).doesNotThrowAnyException();
        }
    }
    @Test void rejectsMySqlBeforeContextRefreshOrDataAccess() {
        try (var context = new GenericApplicationContext()) {
            context.setEnvironment(new MockEnvironment().withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/campus_market"));
            assertThatThrownBy(() -> new H2OnlyTestDatabaseGuard().initialize(context)).isInstanceOf(IllegalStateException.class);
            assertThat(context.isActive()).isFalse();
        }
    }
}
