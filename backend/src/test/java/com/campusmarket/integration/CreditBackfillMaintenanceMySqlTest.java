package com.campusmarket.integration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfEnvironmentVariable(named="M09_MYSQL_TEST_SERVER", matches="jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/")
class CreditBackfillMaintenanceMySqlTest extends CreditBackfillMaintenanceTest {
    private static MySqlCreditDatabase database;
    @DynamicPropertySource static void mysql(DynamicPropertyRegistry properties) { database=new MySqlCreditDatabase(properties); }
    @AfterAll static void cleanup() { if(database!=null) database.close(); }
}
