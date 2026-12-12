package com.campusmarket.m01auth.config;

import com.campusmarket.m01auth.mail.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Arrays;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
@EnableConfigurationProperties(M01Properties.class)
public class M01Configuration {
    @Bean public Clock m01Clock() { return Clock.systemUTC(); }
    @Bean public SecureRandom m01Random() { return new SecureRandom(); }
    @Bean public CampusEmailPolicy campusEmailPolicy(M01Properties properties) {
        if (properties.verificationSecret() == null || properties.verificationSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("M01_VERIFICATION_SECRET must contain at least 32 bytes of random secret material");
        }
        return new CampusEmailPolicy(properties.allowedEmailDomains());
    }
    @Bean public MailSender mailSender(M01Properties properties, Environment environment) {
        if (!properties.mockMailEnabled()) {
            return (recipient, code) -> { throw new MailDeliveryException("Mail adapter not configured", null); };
        }
        requireMockEnvironment(environment.getActiveProfiles());
        Path mailbox=Path.of(properties.mockMailboxDir()).toAbsolutePath().normalize();
        Path uploads=Path.of(properties.uploadDir()).toAbsolutePath().normalize();
        if (mailbox.startsWith(uploads)) throw new IllegalStateException("Mock mailbox must be outside the upload directory");
        return new MockMailSender(mailbox);
    }
    public static void requireMockEnvironment(String... profiles) {
        var active = Arrays.asList(profiles);
        if ((!active.contains("dev") && !active.contains("test")) || active.contains("prod") || active.contains("production")) {
            throw new IllegalStateException("Mock mail requires explicit dev/test and forbids prod/production");
        }
    }
}
