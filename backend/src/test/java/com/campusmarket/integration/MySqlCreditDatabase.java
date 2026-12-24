package com.campusmarket.integration;

import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;

/** One random, localhost-only database per test context; never touches an existing database. */
final class MySqlCreditDatabase implements AutoCloseable {
    private final JdbcTemplate server;
    private final String schema;
    MySqlCreditDatabase(DynamicPropertyRegistry properties) {
        String base=System.getenv("M09_MYSQL_TEST_SERVER");
        if(base==null || !base.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/")) throw new IllegalStateException("Use an isolated localhost MySQL test server URL ending in /");
        String user=System.getenv().getOrDefault("M09_MYSQL_TEST_USER","root");
        String password=System.getenv().getOrDefault("M09_MYSQL_TEST_PASSWORD","");
        server=new JdbcTemplate(new DriverManagerDataSource(base,user,password));
        schema="m09_credit_test_"+UUID.randomUUID().toString().replace("-","");
        server.execute("CREATE DATABASE `"+schema+"` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        String url=base+schema+"?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";
        try {
            var source=new DriverManagerDataSource(url,user,password);
            new ResourceDatabasePopulator(
                new FileSystemResource("src/test/resources/m09-mysql-fixtures.sql"),
                new FileSystemResource("../database/migrations/drafts/V008__m06_m07_review_report.sql"),
                new FileSystemResource("../database/migrations/drafts/V010__m09_credit.sql"),
                new FileSystemResource("../database/migrations/V015__m09_credit_rules_v27.sql"),
                new FileSystemResource("../database/migrations/V016__m09_credit_maintenance.sql")
            ).execute(source);
            properties.add("spring.datasource.url",()->url);
            properties.add("spring.datasource.driver-class-name",()->"com.mysql.cj.jdbc.Driver");
            properties.add("spring.datasource.username",()->user);
            properties.add("spring.datasource.password",()->password);
            properties.add("spring.sql.init.mode",()->"never");
            properties.add("spring.datasource.hikari.transaction-isolation",()->"TRANSACTION_REPEATABLE_READ");
        } catch(RuntimeException failure) { close(); throw failure; }
    }
    public void close() {
        if(schema.matches("m09_credit_test_[a-f0-9]{32}")) server.execute("DROP DATABASE `"+schema+"`");
    }
}
