package com.campusmarket.m05message;

import com.campusmarket.m05message.config.MessageConfiguration;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class MessageConfigurationTest {
    final ApplicationContextRunner context=new ApplicationContextRunner()
        .withBean(com.fasterxml.jackson.databind.ObjectMapper.class,com.fasterxml.jackson.databind.ObjectMapper::new)
        .withUserConfiguration(MessageConfiguration.class);
    @Test void productionRejectsFixturesEvenIfEnabled() {
        context.withPropertyValues("spring.profiles.active=dev,prod","m05.dev-items-enabled=true","m01.mock-mail-enabled=true","server.address=127.0.0.1")
            .run(c->assertThat(c).hasFailed());
    }
    @Test void remoteOrSmtpDevelopmentRejectsFixtures() {
        context.withPropertyValues("spring.profiles.active=dev","m05.dev-items-enabled=true","server.address=0.0.0.0","m01.mock-mail-enabled=true")
            .run(c->assertThat(c).hasFailed());
        context.withPropertyValues("spring.profiles.active=dev","m05.dev-items-enabled=true","server.address=127.0.0.1","m01.mock-mail-enabled=false")
            .run(c->assertThat(c).hasFailed());
    }
    @Test void productionWithoutBExplicitlyUnavailable() {
        context.run(c->{var items=c.getBean(ItemMessagingQuery.class);assertThat(items.find(1)).isNull();assertThatThrownBy(()->items.lock(1)).isInstanceOf(com.campusmarket.m05message.service.M05Exception.class);});
    }
}
