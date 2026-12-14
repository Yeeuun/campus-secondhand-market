package com.campusmarket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages={"com.campusmarket.common", "com.campusmarket.health", "com.campusmarket.demo", "com.campusmarket.m06review", "com.campusmarket.m07report"})
@org.springframework.context.annotation.Import(CampusMarketApplication.TeamModules.class)
public class CampusMarketApplication {
    @org.springframework.context.annotation.Configuration
    @org.springframework.context.annotation.Profile("!demo & !d-test")
    @org.springframework.context.annotation.ComponentScan(basePackages={"com.campusmarket.m01auth", "com.campusmarket.m02item", "com.campusmarket.m03search", "com.campusmarket.m04order", "com.campusmarket.m05message", "com.campusmarket.m08admin", "com.campusmarket.integration.ab", "com.campusmarket.integration.abcd"},
        excludeFilters=@org.springframework.context.annotation.ComponentScan.Filter(type=org.springframework.context.annotation.FilterType.CUSTOM, classes=org.springframework.boot.context.TypeExcludeFilter.class))
    static class TeamModules { }
    public static void main(String[] args) {
        SpringApplication.run(CampusMarketApplication.class, args);
    }
}
