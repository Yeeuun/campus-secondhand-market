package com.campusmarket.m04order.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "m04.order", name = "enabled", havingValue = "true")
public class OrderSchedulingConfiguration {}
