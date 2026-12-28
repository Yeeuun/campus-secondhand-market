package com.campusmarket.m05message.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("m05.risk")
public record MessageRiskProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("3") int threshold,
        @DefaultValue("60") int windowSeconds,
        @DefaultValue("5") int contextMessages,
        @DefaultValue("1200") int contextCharacters,
        @DefaultValue("300") int cooldownSeconds) {
    public MessageRiskProperties {
        if (threshold < 1 || threshold > 100 || windowSeconds < 1 || windowSeconds > 3600
                || contextMessages < 1 || contextMessages > 50 || contextCharacters < 1
                || contextCharacters > 10000 || cooldownSeconds < 1 || cooldownSeconds > 86400)
            throw new IllegalArgumentException("Invalid m05.risk settings");
    }
}
