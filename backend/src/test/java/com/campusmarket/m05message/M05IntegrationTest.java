package com.campusmarket.m05message;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:m05;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql","m05.dev-items-enabled=false"})
@ActiveProfiles("test") @AutoConfigureMockMvc
@Import(MessageAcceptance.Support.class)
@ContextConfiguration(initializers=M05IntegrationTest.H2Guard.class)
class M05IntegrationTest extends MessageAcceptance {
    static class H2Guard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        public void initialize(ConfigurableApplicationContext context) {
            if(!context.getEnvironment().getProperty("spring.datasource.url","").startsWith("jdbc:h2:mem:"))
                throw new IllegalStateException("M05 isolated tests require H2 memory database");
        }
    }
}
