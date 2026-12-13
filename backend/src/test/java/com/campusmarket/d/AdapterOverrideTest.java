package com.campusmarket.d;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import com.campusmarket.dsupport.*;
import java.time.Clock;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdapterOverrideTest {
    @Test void missingSharedUploadAdapterFailsClosedInIntegration() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(ImageConfiguration.class))
            .withBean(JdbcTemplate.class,()->new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:adapterfail","sa","")))
            .run(context->{
                var error=assertThrows(BusinessException.class,()->context.getBean(Ports.ImagePort.class).requireOwnedReviewImages(1,List.of("/uploads/a.png")));
                assertEquals(503,error.status);assertEquals("UPLOAD_ADAPTER_REQUIRED",error.code);
            });
    }
    @org.springframework.boot.test.context.TestConfiguration static class Host {
        @Bean Ports.ImagePort hostImages() {return (owner,urls)->{};}
        @Bean JdbcTemplate jdbc() {return new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:adapter;MODE=MySQL","sa",""));}
        @Bean ObjectMapper json() {return new ObjectMapper();}
        @Bean Ports.ActorPort hostActor() {return new Ports.ActorPort() {
            public long requireUser(jakarta.servlet.http.HttpServletRequest r) {return 99;}
            public void requireCsrf(jakarta.servlet.http.HttpServletRequest r) {}
        };}
        @Bean Ports.OrderPort hostOrders() {return new Ports.OrderPort() {
            public Domain.Order lock(long id) {throw new UnsupportedOperationException();}
            public List<Long> overdueIds(java.time.LocalDateTime cutoff,long after,int limit) {return List.of();}
        };}
        @Bean Ports.TargetPort hostTargets() {return (actor,type,id,order)->{};}
        @Bean Clock hostClock() {return Clock.systemUTC();}
    }
    @Test void hostImageAdapterReplacesDefaultWithoutPrimary() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(ImageConfiguration.class,JdbcTeamAdapters.class,WebSecurity.class))
            .withUserConfiguration(Host.class).run(context->{
                assertNull(context.getStartupFailure());
                assertEquals(1,context.getBeansOfType(Ports.ImagePort.class).size());
                assertEquals(1,context.getBeansOfType(Ports.ActorPort.class).size());
                assertEquals(1,context.getBeansOfType(Ports.OrderPort.class).size());
                assertEquals(1,context.getBeansOfType(Ports.TargetPort.class).size());
                assertEquals(1,context.getBeansOfType(Clock.class).size());
                assertSame(context.getBean("hostImages"),context.getBean(Ports.ImagePort.class));
            });
    }
}
