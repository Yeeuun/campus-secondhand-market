package com.campusmarket.integration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import static org.junit.jupiter.api.Assertions.*;

class CreditRuleMigrationTest {
    @Test void upgradesLegacyReasonsWithoutChangingHistoricalAmounts() throws Exception {
        var database = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        try {
            var jdbc = new JdbcTemplate(database);
            jdbc.execute("""
                CREATE TABLE credit_score_log(id INT PRIMARY KEY, reason_type VARCHAR(32), delta INT, balance INT,
                  CONSTRAINT ck_credit_reason CHECK(reason_type IN
                    ('review','auto_review','no_show','violation','hidden_recalculation')))
                """);
            jdbc.update("INSERT INTO credit_score_log VALUES(1,'auto_review',1,101),(2,'no_show',-10,91),(3,'violation',-20,71),(4,'hidden_recalculation',5,76)");
            String sql = Files.readString(Path.of("../database/migrations/V015__m09_credit_rules_v27.sql"))
                    .replace("DROP CHECK", "DROP CONSTRAINT"); // H2 spelling; all migration data statements are unchanged.
            new ResourceDatabasePopulator(new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8))).execute(database);
            assertEquals(java.util.List.of("review", "no_show_penalty", "violation_penalty", "review_hidden_recalc"),
                    jdbc.queryForList("SELECT reason_type FROM credit_score_log ORDER BY id", String.class));
            assertEquals(java.util.List.of(1, -10, -20, 5), jdbc.queryForList("SELECT delta FROM credit_score_log ORDER BY id", Integer.class));
            assertEquals(java.util.List.of(101, 91, 71, 76), jdbc.queryForList("SELECT balance FROM credit_score_log ORDER BY id", Integer.class));
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                    () -> jdbc.update("INSERT INTO credit_score_log VALUES(5,'violation',-10,66)"));
        } finally { database.shutdown(); }
    }
}
