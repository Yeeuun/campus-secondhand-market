package com.campusmarket.m05message.config;

import com.campusmarket.m05message.service.*;
import com.campusmarket.m01auth.config.M01Configuration;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

@Configuration
public class MessageConfiguration {
    @Bean @ConditionalOnMissingBean(ItemMessagingQuery.class)
    ItemMessagingQuery itemMessagingQuery(Environment environment, ObjectMapper json) {
        if (!environment.getProperty("m05.dev-items-enabled",Boolean.class,false)) return new ItemMessagingQuery() {
            public Item find(long id) { return null; }
            public Item lock(long id) { throw new M05Exception(503,"ITEM_SERVICE_UNAVAILABLE","商品服务尚未接入"); }
        };
        M01Configuration.requireMockEnvironment(environment.getActiveProfiles());
        if (!environment.getProperty("m01.mock-mail-enabled",Boolean.class,false)
                || !"127.0.0.1".equals(environment.getProperty("server.address")))
            throw new IllegalStateException("M05 fixtures require explicit Mock and loopback binding");
        Path target=Path.of("target").toAbsolutePath().normalize();
        Path catalog=Path.of(environment.getProperty("m05.dev-catalog-path","./target/m05-dev-items.json")).toAbsolutePath().normalize();
        if (!catalog.startsWith(target)) throw new IllegalStateException("Fixture catalog must remain under target");
        return new ItemMessagingQuery() {
            public Item find(long id) {
                try {
                    for (Item item:json.readValue(Files.readAllBytes(catalog),Item[].class)) if (item.id()==id) return item;
                    return null;
                } catch (Exception failure) { throw new M05Exception(503,"ITEM_SERVICE_UNAVAILABLE","本机测试商品记录不可用"); }
            }
            public Item lock(long id) { return find(id); } // Test-only file, no production locking guarantee.
        };
    }
}
