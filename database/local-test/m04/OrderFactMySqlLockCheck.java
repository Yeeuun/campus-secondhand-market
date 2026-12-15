import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Runs only against the existing local M04 isolation database; creates and deletes one order. */
public class OrderFactMySqlLockCheck {
    private static int checks;
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isEmpty()) throw new IllegalStateException("DB_PASSWORD is required");
        String url = "jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev?serverTimezone=Asia/Shanghai";
        String username = System.getenv().getOrDefault("DB_USERNAME", "root");
        var source = new DriverManagerDataSource(url, username, password);
        var jdbc = new JdbcTemplate(source);
        check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database");
        var repository = new TradeOrderRepository(jdbc);
        var service = new OrderModuleCollaborationService(repository, null, null, null, null);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var order = new TradeOrder();
        order.setItemId(100L); order.setBuyerId(2L); order.setSellerId(1L);
        order.setItemTitleSnapshot("lock test"); order.setItemPriceSnapshot(new BigDecimal("1.00"));
        order.setItemCoverSnapshot(""); order.setStatus(OrderStatus.PENDING_CONFIRM);
        order.setAppointTime(LocalDateTime.of(2030, 1, 2, 12, 0)); order.setAppointPlace("lock test");
        long id = repository.insert(order);
        try {
            var before = jdbc.queryForMap("SELECT status, appoint_time, agreed_at, buyer_confirmed_at, seller_confirmed_at, completed_at, cancelled_at, created_at, updated_at FROM trade_order WHERE id=?", id);
            try { service.findOrderFactForUpdate(id); throw new AssertionError("missing transaction accepted"); }
            catch (IllegalStateException expected) { check(true, "no transaction rejected"); }
            var readOnly = new TransactionTemplate(new DataSourceTransactionManager(source));
            readOnly.setReadOnly(true);
            try { readOnly.executeWithoutResult(s -> service.findOrderFactForUpdate(id)); throw new AssertionError("read-only transaction accepted"); }
            catch (IllegalStateException expected) { check(true, "read-only transaction rejected"); }
            for (boolean rollback : new boolean[]{false, true}) {
                var executor = Executors.newSingleThreadExecutor();
                try {
                    tx.executeWithoutResult(status -> {
                        var fact = service.findOrderFactForUpdate(id).orElseThrow();
                        check(fact.orderId() == id && fact.itemId() == 100 && fact.status() == OrderStatus.PENDING_CONFIRM,
                                "locked fact");
                        var started = new CountDownLatch(1);
                        var future = executor.submit(() -> {
                            try (var connection = DriverManager.getConnection(url, username, password)) {
                                connection.setAutoCommit(false);
                                try (var statement = connection.prepareStatement("UPDATE trade_order SET appoint_place=appoint_place WHERE id=?")) {
                                    statement.setLong(1, id);
                                    started.countDown();
                                    int count = statement.executeUpdate();
                                    connection.rollback();
                                    return count;
                                }
                            }
                        });
                        try {
                            check(started.await(5, TimeUnit.SECONDS), "second connection ready");
                            try { future.get(1, TimeUnit.SECONDS); throw new AssertionError("update did not block"); }
                            catch (TimeoutException expected) { check(true, "update blocked"); }
                        } catch (Exception e) { throw new RuntimeException(e); }
                        if (rollback) status.setRollbackOnly();
                        // Wait after the outer transaction releases its lock.
                        pending = future;
                    });
                    check(pending.get(5, TimeUnit.SECONDS) == 1, "update resumed after transaction");
                } finally { executor.shutdownNow(); executor.awaitTermination(5, TimeUnit.SECONDS); }
            }
            var after = jdbc.queryForMap("SELECT status, appoint_time, agreed_at, buyer_confirmed_at, seller_confirmed_at, completed_at, cancelled_at, created_at, updated_at FROM trade_order WHERE id=?", id);
            check(before.equals(after), "status and business times unchanged");
        } finally {
            check(jdbc.update("DELETE FROM trade_order WHERE id=?", id) == 1, "created order deleted");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE id=?", Long.class, id) == 0, "cleanup verified");
        }
        System.out.println("OrderFactMySqlLockCheck: " + checks + " checks passed (commit and rollback)");
    }
    private static java.util.concurrent.Future<Integer> pending;
}
