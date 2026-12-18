package com.campusmarket.m01auth;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:identity;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000")
@ActiveProfiles("test") @AutoConfigureMockMvc @ContextConfiguration(initializers=H2OnlyTestDatabaseGuard.class) @Import({IdentityAcceptance.Support.class, M01IsolatedAdapters.class})
class IdentityIntegrationTest extends IdentityAcceptance {}
