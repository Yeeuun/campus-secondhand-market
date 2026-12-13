package com.campusmarket.integration;

import com.campusmarket.common.BusinessException;
import com.campusmarket.m06review.dto.OrderSnapshot;
import com.campusmarket.common.security.ActorPort;
import com.campusmarket.m06review.service.OrderPort;
import com.campusmarket.m06review.service.ImagePort;
import com.campusmarket.m07report.service.TargetPort;
import com.campusmarket.common.config.ImageConfiguration;
import com.campusmarket.common.config.DemoJdbcAdapters;
import com.campusmarket.common.config.WebSecurity;
import com.campusmarket.common.config.DemoActorConfiguration;
import com.campusmarket.common.config.TeamServiceConfiguration;
import com.campusmarket.common.config.ModuleConfiguration;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import java.time.Clock;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdapterOverrideTest {
    @Test void missingSharedUploadAdapterFailsClosedInIntegration() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(ImageConfiguration.class))
            .withBean(JdbcTemplate.class,()->new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:adapterfail","sa","")))
            .run(context->{
                var error=assertThrows(BusinessException.class,()->context.getBean(ImagePort.class).requireOwnedReviewImages(1,List.of("/uploads/a.png")));
                assertEquals(503,error.status);assertEquals("UPLOAD_ADAPTER_REQUIRED",error.code);
            });
    }
    @org.springframework.boot.test.context.TestConfiguration static class Host {
        @Bean ImagePort hostImages() {return (owner,urls)->{};}
        @Bean JdbcTemplate jdbc() {return new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:adapter;MODE=MySQL","sa",""));}
        @Bean ObjectMapper json() {return new ObjectMapper();}
        @Bean ActorPort hostActor() {return new ActorPort() {
            public long requireUser(jakarta.servlet.http.HttpServletRequest r) {return 99;}
            public void requireCsrf(jakarta.servlet.http.HttpServletRequest r) {}
        };}
        @Bean OrderPort hostOrders() {return new OrderPort() {
            public OrderSnapshot lock(long id) {throw new UnsupportedOperationException();}
            public List<Long> overdueIds(java.time.LocalDateTime cutoff,long after,int limit) {return List.of();}
        };}
        @Bean TargetPort hostTargets() {return (actor,type,id,order)->{};}
        @Bean Clock hostClock() {return Clock.systemUTC();}
    }
    @Test void hostImageAdapterReplacesDefaultWithoutPrimary() {
        verifyReplacement("integration");
        verifyReplacement("test");
    }
    private void verifyReplacement(String profile) {
        new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
            .withConfiguration(AutoConfigurations.of(ImageConfiguration.class,DemoJdbcAdapters.class,DemoActorConfiguration.class,TeamServiceConfiguration.class,ModuleConfiguration.class,WebSecurity.class))
            .withUserConfiguration(Host.class).run(context->{
                assertNull(context.getStartupFailure());
                assertEquals(1,context.getBeansOfType(ImagePort.class).size());
                assertEquals(1,context.getBeansOfType(ActorPort.class).size());
                assertEquals(1,context.getBeansOfType(OrderPort.class).size());
                assertEquals(1,context.getBeansOfType(TargetPort.class).size());
                assertEquals(1,context.getBeansOfType(Clock.class).size());
                assertSame(context.getBean("hostImages"),context.getBean(ImagePort.class));
            });
    }
}
