package com.campusmarket.m01auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("m01.smtp")
public record SmtpProperties(boolean enabled, String from) { }
