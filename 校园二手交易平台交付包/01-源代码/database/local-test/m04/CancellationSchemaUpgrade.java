import java.sql.DriverManager;

/** Additive nullable cancellation metadata upgrade for the isolated M04 test database only. */
public final class CancellationSchemaUpgrade {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?"))
            throw new IllegalArgumentException("Only local campus_market_m04_dev is allowed");
        try (var db = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
             var statement = db.createStatement()) {
            try (var row = statement.executeQuery("SELECT DATABASE()")) {
                if (!row.next() || !"campus_market_m04_dev".equals(row.getString(1)))
                    throw new IllegalStateException("Unexpected database");
            }
            int present;
            try (var row = statement.executeQuery("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='trade_order' AND column_name IN ('cancel_reason','cancelled_at')")) {
                row.next();
                present = row.getInt(1);
            }
            if (args.length == 1 && "inspect".equals(args[0])) {
                long count;
                try (var row = statement.executeQuery("SELECT COUNT(*) FROM trade_order")) {
                    row.next();
                    count = row.getLong(1);
                }
                String item = null;
                try (var itemRow = statement.executeQuery("SELECT status FROM item WHERE id=100")) {
                    if (itemRow.next()) item = itemRow.getString(1);
                }
                System.out.printf("database=campus_market_m04_dev orders=%d item100=%s cancellationColumns=%d%n", count, item, present);
                return;
            }
            if (args.length != 0) throw new IllegalArgumentException("Optional argument: inspect");
            if (present == 2) {
                System.out.println("Cancellation metadata columns already exist; no change made");
            } else if (present == 0) {
                statement.execute("ALTER TABLE trade_order ADD cancel_reason VARCHAR(200) NULL, ADD cancelled_at DATETIME NULL");
                System.out.println("Added nullable cancellation metadata; historical rows remain NULL");
            } else {
                throw new IllegalStateException("Partial cancellation schema detected; inspect table before proceeding");
            }
        }
    }
}
