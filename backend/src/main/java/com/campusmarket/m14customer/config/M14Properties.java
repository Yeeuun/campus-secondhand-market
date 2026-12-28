package com.campusmarket.m14customer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("campus.m14")
public record M14Properties(@DefaultValue("500") int questionLimit,
                            @DefaultValue("10") int summaryMinMessages,
                            @DefaultValue("500") int summaryMinCharacters,
                            @DefaultValue("100") int summaryMaxMessages,
                            @DefaultValue("10000") int summaryMaxCharacters,
                            @DefaultValue("20") int callsPerMinute) {
    public M14Properties {
        if (questionLimit < 1 || questionLimit > 2000 || summaryMinMessages < 1 || summaryMinMessages > 10000
                || summaryMinCharacters < 1 || summaryMinCharacters > 100000
                || summaryMaxMessages < 1 || summaryMaxMessages > 100 || summaryMaxCharacters < 1
                || summaryMaxCharacters > 10000 || callsPerMinute < 1 || callsPerMinute > 1000)
            throw new IllegalArgumentException("Invalid M14 limits");
    }
}
