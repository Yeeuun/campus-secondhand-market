package com.campusmarket.m10audit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.jdbc.core.JdbcTemplate;

public final class AuditDeliveryTestSchema {
    private AuditDeliveryTestSchema() {}

    public static void apply(JdbcTemplate jdbc) throws IOException {
        String migration = Files.readString(Path.of("../database/migrations/V013__m10_conversation_risk_delivery.sql"))
                .replace("ADD COLUMN", "ADD COLUMN IF NOT EXISTS")
                .replace("CREATE INDEX", "CREATE INDEX IF NOT EXISTS");
        for (String sql : migration.split(";")) if (!sql.isBlank()) jdbc.execute(sql);
    }
}
