import java.sql.DriverManager;

/** One-time additive upgrade for the empty, dedicated M04 test database only. */
public final class SnapshotSchemaUpgrade {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?"))
            throw new IllegalArgumentException("Only local campus_market_m04_dev is allowed");
        try (var db = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
             var statement = db.createStatement()) {
            try (var row = statement.executeQuery("SELECT DATABASE(), (SELECT COUNT(*) FROM trade_order), (SELECT COUNT(*) FROM item WHERE id=100 AND seller_id=1 AND status='on_sale')")) {
                if (!row.next() || !"campus_market_m04_dev".equals(row.getString(1)) || row.getLong(2) != 0 || row.getLong(3) != 1)
                    throw new IllegalStateException("Unexpected database or existing test data");
            }
            try (var row = statement.executeQuery("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND ((table_name='item' AND column_name IN ('title','price','cover')) OR (table_name='trade_order' AND column_name IN ('item_title_snapshot','item_price_snapshot','item_cover_snapshot')))")) {
                row.next();
                if (row.getInt(1) != 0) throw new IllegalStateException("Snapshot upgrade already present or schema differs");
            }
            statement.execute("ALTER TABLE item ADD title VARCHAR(40) NOT NULL DEFAULT '测试商品', ADD price DECIMAL(10,2) NOT NULL DEFAULT 12.50, ADD cover VARCHAR(255) NOT NULL DEFAULT '/uploads/test.jpg'");
            statement.execute("ALTER TABLE trade_order ADD item_title_snapshot VARCHAR(40) NOT NULL, ADD item_price_snapshot DECIMAL(10,2) NOT NULL, ADD item_cover_snapshot VARCHAR(255) NOT NULL, ADD INDEX idx_m04_order_item_buyer_status (item_id,buyer_id,status)");
            System.out.println("Upgraded empty local M04 test tables");
        }
    }
}
