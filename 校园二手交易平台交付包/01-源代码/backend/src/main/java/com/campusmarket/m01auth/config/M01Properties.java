package com.campusmarket.m01auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("m01")
public record M01Properties(String allowedEmailDomains, String verificationSecret, boolean mockMailEnabled,
                            String mockMailboxDir, String uploadDir) { }
