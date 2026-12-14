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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration
@EnableConfigurationProperties({M01Properties.class, SmtpProperties.class})
public class M01Configuration {
    @Bean public Clock m01Clock() { return Clock.system(java.time.ZoneId.of("Asia/Shanghai")); }
    @Bean public SecureRandom m01Random() { return new SecureRandom(); }
    @Bean public CampusEmailPolicy campusEmailPolicy(M01Properties properties) {
        if (properties.verificationSecret() == null || properties.verificationSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("M01_VERIFICATION_SECRET must contain at least 32 bytes of random secret material");
        }
        return new CampusEmailPolicy(properties.allowedEmailDomains());
    }
    @Bean public MailSender m01MailSender(M01Properties properties, SmtpProperties smtp, Environment environment,
            ObjectProvider<JavaMailSender> transport, CampusEmailPolicy policy) {
        if (smtp.enabled()) {
            if (properties.mockMailEnabled()) throw new IllegalStateException("Choose exactly one mail mode: SMTP or Mock");
            String username=environment.getProperty("spring.mail.username", "");
            String password=environment.getProperty("spring.mail.password", "");
            if (username.isBlank() || password.isBlank() || smtp.from()==null || !smtp.from().equalsIgnoreCase(username)) {
                throw new IllegalStateException("SMTP requires credentials and From matching the authenticated account");
            }
            JavaMailSender sender=transport.getIfAvailable();
            if(sender==null) throw new IllegalStateException("JavaMailSender not configured");
            return new SmtpMailSender(sender, policy, smtp.from());
        }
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
