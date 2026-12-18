import java.sql.DriverManager;

/** Creates only the test-only notice recorder in the dedicated M04 isolation database. */
public final class OrderNoticeSchemaUpgrade {
    public static void main(String[] args) throws Exception {
        String url = required("DB_URL");
        if (!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev")) {
            throw new IllegalArgumentException("Only campus_market_m04_dev on loopback is allowed");
        }
        try (var connection = DriverManager.getConnection(url, required("DB_USERNAME"), required("DB_PASSWORD"))) {
            String database;
            try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT DATABASE()")) {
                result.next(); database = result.getString(1);
            }
            if (!"campus_market_m04_dev".equals(database)) {
                throw new IllegalArgumentException("Unexpected database: " + database);
            }
            long orders;
            try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT COUNT(*) FROM trade_order")) {
                result.next(); orders = result.getLong(1);
            }
            if (orders != 0) throw new IllegalStateException("Clean the dedicated test run first; existing orders found");
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS m04_test_order_notice ("
                        + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, order_id BIGINT NOT NULL, "
                        + "item_id BIGINT NOT NULL, buyer_id BIGINT NOT NULL, seller_id BIGINT NOT NULL, "
                        + "recipient_id BIGINT NOT NULL, event_type VARCHAR(40) NOT NULL, "
                        + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                        + "INDEX idx_m04_test_notice_order(order_id,event_type,recipient_id), "
                        + "CONSTRAINT fk_m04_test_notice_order FOREIGN KEY(order_id) "
                        + "REFERENCES trade_order(id) ON DELETE CASCADE) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            }
            System.out.println("Ready: m04_test_order_notice in campus_market_m04_dev; no orders modified.");
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
