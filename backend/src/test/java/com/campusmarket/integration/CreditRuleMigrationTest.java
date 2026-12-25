package com.campusmarket.integration;

import java.util.UUID;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the unmodified MySQL script, including conditional DDL and retry. */
@EnabledIfEnvironmentVariable(named="M09_MYSQL_TEST_SERVER", matches="jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/")
class CreditRuleMigrationTest {
    @ParameterizedTest @ValueSource(booleans={true,false})
    void upgradesLegacyReasonsWithOrWithoutTheOriginalConstraint(boolean hasConstraint) {
        String base=System.getenv("M09_MYSQL_TEST_SERVER");
        String user=System.getenv().getOrDefault("M09_MYSQL_TEST_USER","root");
        String password=System.getenv().getOrDefault("M09_MYSQL_TEST_PASSWORD","");
        var server=new JdbcTemplate(new DriverManagerDataSource(base,user,password));
        String schema="m09_migration_test_"+UUID.randomUUID().toString().replace("-","");
        server.execute("CREATE DATABASE `"+schema+"`");
        try {
            var source=new DriverManagerDataSource(base+schema,user,password);
            var jdbc=new JdbcTemplate(source);
            jdbc.execute("CREATE TABLE credit_score_log(id INT PRIMARY KEY,reason_type VARCHAR(32),delta INT,balance INT) ENGINE=InnoDB");
            if(hasConstraint) jdbc.execute("ALTER TABLE credit_score_log ADD CONSTRAINT ck_credit_reason CHECK(reason_type IN ('review','auto_review','no_show','violation','hidden_recalculation'))");
            jdbc.update("INSERT INTO credit_score_log VALUES(1,'auto_review',1,101),(2,'no_show',-10,91),(3,'violation',-20,71),(4,'hidden_recalculation',5,76)");
            var migration=new ResourceDatabasePopulator(new FileSystemResource("../database/migrations/V015__m09_credit_rules_v27.sql"));
            migration.execute(source);
            migration.execute(source);
            assertEquals(java.util.List.of("review", "no_show_penalty", "violation_penalty", "review_hidden_recalc"),
                    jdbc.queryForList("SELECT reason_type FROM credit_score_log ORDER BY id", String.class));
            assertEquals(java.util.List.of(1, -10, -20, 5), jdbc.queryForList("SELECT delta FROM credit_score_log ORDER BY id", Integer.class));
            assertEquals(java.util.List.of(101, 91, 71, 76), jdbc.queryForList("SELECT balance FROM credit_score_log ORDER BY id", Integer.class));
            var rejected=assertThrows(org.springframework.dao.DataAccessException.class,
                    () -> jdbc.update("INSERT INTO credit_score_log VALUES(5,'violation',-10,66)"));
            assertEquals(3819,((java.sql.SQLException)rejected.getRootCause()).getErrorCode());
        } finally { server.execute("DROP DATABASE `"+schema+"`"); }
    }
}
