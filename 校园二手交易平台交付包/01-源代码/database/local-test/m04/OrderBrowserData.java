import java.sql.DriverManager;

/** Test-only fixture inspector for local campus_market_m04_dev. */
public final class OrderBrowserData {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?"))
            throw new IllegalArgumentException("Use only local campus_market_m04_dev");
        if (args.length != 1) throw new IllegalArgumentException("seed or inspect required");
        try (var db = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"))) {
            try (var statement = db.createStatement()) {
                switch (args[0]) {
                    case "seed" -> {
                        for (int id = 301; id <= 305; id++)
                            statement.executeUpdate("INSERT INTO item (id,seller_id,status) VALUES (" + id + ",1,'on_sale')");
                    }
                    case "inspect" -> {
                        try (var rows = statement.executeQuery("SELECT id,item_id,buyer_id,seller_id,status,appoint_time,buyer_confirmed_at,seller_confirmed_at,cancel_by,cancel_reason,cancelled_at FROM trade_order ORDER BY id")) {
                            while (rows.next()) System.out.printf("order=%d item=%d buyer=%d seller=%d status=%s appoint=%s buyerAt=%s sellerAt=%s cancelBy=%s cancelReason=%s cancelledAt=%s%n",
                                rows.getLong(1), rows.getLong(2), rows.getLong(3), rows.getLong(4), rows.getString(5), rows.getString(6), rows.getString(7), rows.getString(8), rows.getString(9), rows.getString(10), rows.getString(11));
                        }
                        try (var rows = statement.executeQuery("SELECT @@session.time_zone, NOW(), UTC_TIMESTAMP()")) {
                            rows.next();
                            System.out.printf("mysqlTimeZone=%s mysqlNow=%s utcNow=%s%n", rows.getString(1), rows.getString(2), rows.getString(3));
                        }
                        try (var rows = statement.executeQuery("SELECT id,status FROM item WHERE id=100 OR id BETWEEN 301 AND 305 ORDER BY id")) {
                            while (rows.next()) System.out.printf("item=%d status=%s%n", rows.getLong(1), rows.getString(2));
                        }
                        try (var rows = statement.executeQuery("SELECT COUNT(*) FROM m04_test_order_notice")) {
                            rows.next(); System.out.printf("testNoticeRows=%d%n", rows.getLong(1));
                        }
                    }
                    default -> throw new IllegalArgumentException("seed or inspect required");
                }
            }
        }
    }
}
