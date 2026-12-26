package com.campusmarket.m04order.integration;

import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in; minimal dedicated schema, transaction fixtures always rolled back. */
@EnabledIfEnvironmentVariable(named="CD_MYSQL_TEST", matches="true")
class CompletedOrderMySqlTest {
    @Test void realMySqlBoundariesPaginationAndNoSideEffects() throws Exception {
        String url = System.getenv("CD_MYSQL_URL");
        assertNotNull(url);
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_cd_repro2_test(?:\\?.*)?"));
        String marker = "cd-scan-" + UUID.randomUUID();
        try (var connection = DriverManager.getConnection(url,
                System.getenv("CD_MYSQL_USER"), System.getenv("CD_MYSQL_PASSWORD"))) {
            assertEquals("MySQL", connection.getMetaData().getDatabaseProductName());
            assertEquals("campus_market_cd_repro2_test", connection.getCatalog());
            var jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM trade_order", Long.class),
                    "Dedicated fixture table must be empty; never alter existing records");
            assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM message", Long.class));
            connection.setAutoCommit(false);
            try {
                var cutoff = LocalDateTime.of(2026, 12, 14, 12, 0, 0, 123456000);
                String[] statuses = {"completed", "completed", "completed", "completed",
                        "pending_confirm", "pending_trade", "cancelled", "rejected", "completed", "completed"};
                for (int i = 0; i < statuses.length; i++) {
                    LocalDateTime time = i == 3 ? null : i == 2 ? cutoff.plusNanos(1000)
                            : i == 1 ? cutoff : cutoff.minusNanos(1000);
                    jdbc.update("INSERT INTO trade_order(id,status,completed_at,test_marker) VALUES(?,?,?,?)",
                            i + 1L, statuses[i], time, marker);
                }
                jdbc.update("INSERT INTO message(id,test_marker) VALUES(?,?)", 1L, marker);
                var beforeOrders = jdbc.queryForList("SELECT * FROM trade_order ORDER BY id");
                var beforeMessages = jdbc.queryForList("SELECT * FROM message ORDER BY id");
                var orders = new TradeOrderRepository(jdbc);
                assertEquals(List.of(1L, 2L, 9L, 10L), orders.findCompletedBefore(cutoff, 0, 1000));
                assertEquals(List.of(9L, 10L), orders.findCompletedBefore(cutoff, 2, 1000));
                assertEquals(List.of(1L), orders.findCompletedBefore(cutoff, 0, 1));
                var all = new ArrayList<Long>();
                long cursor = 0;
                while (true) {
                    var page = orders.findCompletedBefore(cutoff, cursor, 2);
                    if (page.isEmpty()) break;
                    assertTrue(page.size() <= 2);
                    for (long id : page) { assertTrue(id > cursor); cursor = id; all.add(id); }
                }
                assertEquals(List.of(1L, 2L, 9L, 10L), all);
                assertTrue(orders.findCompletedBefore(cutoff, 10, 1000).isEmpty());
                assertTrue(orders.findCompletedBefore(cutoff.minusSeconds(1), 0, 1000).isEmpty());
                assertThrows(IllegalArgumentException.class, () -> orders.findCompletedBefore(null, 0, 1));
                assertThrows(IllegalArgumentException.class, () -> orders.findCompletedBefore(cutoff, -1, 1));
                for (int limit : new int[]{-1, 0, 1001}) {
                    assertThrows(IllegalArgumentException.class, () -> orders.findCompletedBefore(cutoff, 0, limit));
                }
                assertEquals(beforeOrders, jdbc.queryForList("SELECT * FROM trade_order ORDER BY id"));
                assertEquals(beforeMessages, jdbc.queryForList("SELECT * FROM message ORDER BY id"));
                var plans = new ArrayList<String>();
                for (long after : new long[]{0, 2}) {
                    plans.add("afterId=" + after + " " + jdbc.queryForList(
                            "EXPLAIN SELECT id FROM trade_order WHERE status=? AND completed_at IS NOT NULL AND completed_at<=? AND id>? ORDER BY id ASC LIMIT ?",
                            "completed", cutoff, after, 2));
                }
                Files.write(Path.of("target/cd-mysql-explain.txt"), plans);
            } finally {
                connection.rollback();
                connection.setAutoCommit(true);
            }
            assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM trade_order", Long.class));
            assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM message", Long.class));
            Files.writeString(Path.of("target/cd-mysql-result.txt"),
                    "PASS: MySQL cutoff microsecond boundaries, all five statuses, null completion, cursor, limits 1/1000 and invalid limits, multipage order/completeness, empty results, exact row snapshots unchanged.\nFixture marker: "
                            + marker + "\nRollback verified: trade_order=0, message=0.\n");
        }
    }
}
