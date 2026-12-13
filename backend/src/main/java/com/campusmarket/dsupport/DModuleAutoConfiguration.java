package com.campusmarket.dsupport;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Allows the ordinary (non-executable) JAR to be used in the team's Boot application. */
@AutoConfiguration
@ComponentScan(basePackages="com.campusmarket.d",excludeFilters={
    @ComponentScan.Filter(type=FilterType.CUSTOM,classes=TypeExcludeFilter.class),
    @ComponentScan.Filter(type=FilterType.CUSTOM,classes=AutoConfigurationExcludeFilter.class)
})
@EnableScheduling
public class DModuleAutoConfiguration {}
