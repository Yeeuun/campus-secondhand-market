package com.campusmarket.m05message.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MessageRiskProperties.class)
class MessageRiskConfiguration {}
