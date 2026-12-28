package com.campusmarket.m01auth;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Manual opt-in connection/authentication probe. Never sends any message. */
@EnabledIfEnvironmentVariable(named="M01_SMTP_CONNECTION_TEST", matches="true")
class SmtpConnectionTest {
    @Test void authenticatedTlsConnection() {
        JavaMailSenderImpl sender=new JavaMailSenderImpl();
        sender.setHost(System.getenv().getOrDefault("CAMPUSMARKET_SMTP_HOST","smtp.qq.com"));
        sender.setPort(Integer.parseInt(System.getenv().getOrDefault("CAMPUSMARKET_SMTP_PORT","465")));
        sender.setUsername(System.getenv("CAMPUSMARKET_SMTP_USERNAME"));
        sender.setPassword(System.getenv("CAMPUSMARKET_SMTP_AUTH_CODE"));
        Properties options=sender.getJavaMailProperties();
        options.setProperty("mail.smtp.auth","true");
        options.setProperty("mail.smtp.ssl.enable","true");
        options.setProperty("mail.smtp.ssl.checkserveridentity","true");
        options.setProperty("mail.smtp.connectiontimeout","3000");
        options.setProperty("mail.smtp.timeout","5000");
        options.setProperty("mail.smtp.writetimeout","5000");
        options.setProperty("mail.debug","false");
        try { sender.testConnection(); }
        catch(Exception failure) {
            // Do not include the provider exception or authenticated identity in test reports.
            throw new AssertionError("SMTP connection/authentication failed; check local credentials, TLS and network without enabling debug logs");
        }
    }
}
