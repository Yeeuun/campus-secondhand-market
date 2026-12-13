package com.campusmarket.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@AutoConfiguration
@EnableScheduling
@Import(ProfileGuard.class)
public class ModuleConfiguration {
    @Bean @ConditionalOnMissingBean
    Clock clock() { return Clock.system(ZoneId.of("Asia/Shanghai")); }
}
