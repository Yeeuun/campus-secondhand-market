package com.campusmarket.integration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Opt-in, localhost-only: creates a uniquely named disposable schema, never campus_market.
 * Runs the same HTTP, replay, concurrency, backfill and rollback contracts on actual MySQL.
 * Credentials are environment-only. The generated schema is dropped after the tests.
 */
@EnabledIfEnvironmentVariable(named="M09_MYSQL_TEST_SERVER", matches="jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/")
@SpringBootTest(classes=com.campusmarket.integration.m09fixture.M09TestConfiguration.class)
class CreditMySqlTest extends CreditIntegrationTest {
    private static MySqlCreditDatabase database;
    @DynamicPropertySource static void mysql(DynamicPropertyRegistry properties) {
        database=new MySqlCreditDatabase(properties);
    }
    @AfterAll static void removeGeneratedSchema() {
        if(database!=null) database.close();
    }
}
