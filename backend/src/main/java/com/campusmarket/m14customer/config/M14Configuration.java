package com.campusmarket.m14customer.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(M14Properties.class)
public class M14Configuration {}
