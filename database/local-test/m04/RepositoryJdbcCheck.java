import com.campusmarket.m04order.entity.CancelBy;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Manual M04-only JDBC check. All inserted orders are rolled back. */
public final class RepositoryJdbcCheck {
    private static int checks;

    public static void main(String[] args) throws Exception {
        String url = required("DB_URL");
        if (!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev")) {
            throw new IllegalArgumentException("DB_URL must target campus_market_m04_dev on local MySQL");
        }
        String user = required("DB_USERNAME");
        String password = required("DB_PASSWORD");
        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setAutoCommit(false);
            try {
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database target");
                TradeOrderRepository repository = new TradeOrderRepository(jdbc);
                LocalDateTime future = LocalDateTime.of(2027, 1, 1, 12, 0);
                long first = repository.insert(order(2L, OrderStatus.PENDING_CONFIRM, null, null, future));
                TradeOrder cancelled = order(2L, OrderStatus.CANCELLED, CancelBy.SYSTEM,
                        LocalDateTime.of(2026, 12, 12, 12, 0), future);
                cancelled.setCancelReason("商品已下架");
                cancelled.setCancelledAt(LocalDateTime.of(2026, 12, 12, 12, 30));
                long second = repository.insert(cancelled);
                long third = repository.insert(order(3L, OrderStatus.PENDING_TRADE, null, null, future));
                check(first > 0 && second > first && third > second, "generated IDs");
                TradeOrder loaded = repository.findById(second).orElseThrow();
                check(loaded.getStatus() == OrderStatus.CANCELLED && loaded.getCancelBy() == CancelBy.SYSTEM,
                        "enum values");
                check("商品已下架".equals(loaded.getCancelReason())
                        && loaded.getCancelledAt().equals(LocalDateTime.of(2026, 12, 12, 12, 30)),
                        "cancellation reason and time mapping");
                check(loaded.getBuyerId() == 2L && loaded.getSellerId() == 1L && loaded.getItemId() == 100L,
                        "ID fields");
                check(loaded.getBuyerConfirmedAt().equals(LocalDateTime.of(2026, 12, 12, 12, 0))
                        && loaded.getSellerConfirmedAt() == null && loaded.getCompletedAt() == null,
                        "nullable confirmation times");
                check(repository.findById(first).orElseThrow().getAgreedAt() == null,
                        "nullable agreed time");
                check(repository.findById(Long.MAX_VALUE).isEmpty(), "missing ID");
                check(ids(repository.findByBuyerId(2L, 1, 1)).equals(List.of(second)), "buyer page 1");
                check(ids(repository.findByBuyerId(2L, 2, 1)).equals(List.of(first)), "buyer page 2");
                check(repository.findByBuyerId(2L, 3, 1).isEmpty(), "empty page");
                check(ids(repository.findByBuyerId(3L, 1, 10)).equals(List.of(third)), "buyer isolation");
                check(ids(repository.findBySellerId(1L, 1, 3)).equals(List.of(third, second, first)),
                        "seller stable order");
                check(repository.findBySellerId(2L, 1, 10).isEmpty(), "seller isolation");
                rejectsPage(repository, 0, 1);
                rejectsPage(repository, 1, 0);
                rejectsPage(repository, 1, 101);
                check(repository.findByBuyerId(2L, 1, 100).size() == 2, "page size upper bound");
                System.out.println("PASS: " + checks + " JDBC checks; inserted rows will be rolled back");
            } finally {
                connection.rollback();
            }
        }
    }

    private static TradeOrder order(long buyer, OrderStatus status, CancelBy source,
                                    LocalDateTime buyerConfirmedAt, LocalDateTime appointment) {
        TradeOrder order = new TradeOrder();
        order.setItemTitleSnapshot("测试商品"); order.setItemPriceSnapshot(new java.math.BigDecimal("12.50")); order.setItemCoverSnapshot("/uploads/test.jpg");
        order.setItemId(100L);
        order.setBuyerId(buyer);
        order.setSellerId(1L);
        order.setStatus(status);
        order.setAppointTime(appointment);
        order.setAppointPlace("校园图书馆门口");
        order.setBuyerConfirmedAt(buyerConfirmedAt);
        order.setCancelBy(source);
        return order;
    }

    private static List<Long> ids(List<TradeOrder> orders) {
        return orders.stream().map(TradeOrder::getId).toList();
    }

    private static void rejectsPage(TradeOrderRepository repository, int page, int size) {
        try {
            repository.findByBuyerId(2L, page, size);
            throw new AssertionError("Invalid page accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
        checks++;
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }
}
