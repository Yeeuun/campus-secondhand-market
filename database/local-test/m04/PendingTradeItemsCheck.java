import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** MySQL isolation check; all inserted fixtures are rolled back. */
public class PendingTradeItemsCheck {
    private static final long SELLER = 981300, OTHER = 981301, EMPTY = 981302;
    private static int checks;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
    public static void main(String[] args) {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("DB_PASSWORD required");
        String url = "jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev?serverTimezone=Asia/Shanghai";
        var source = new DriverManagerDataSource(url, System.getenv().getOrDefault("DB_USERNAME", "root"), password);
        var jdbc = new JdbcTemplate(source);
        check("campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class)), "database");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE id IN (?,?,?)", Long.class, SELLER, OTHER, EMPTY) == 0, "user IDs free");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id BETWEEN ? AND ?", Long.class, SELLER, EMPTY + 5) == 0, "item IDs free");
        var repository = new TradeOrderRepository(jdbc);
        var service = new OrderModuleCollaborationService(repository, null, null, null, null);
        for (long invalid : new long[]{0, -1}) {
            try { service.findPendingTradeItemIds(invalid); throw new AssertionError("invalid seller accepted"); }
            catch (IllegalArgumentException expected) { checks++; }
        }
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(tx -> {
            try {
                for (long user : new long[]{SELLER, OTHER, EMPTY}) jdbc.update("INSERT INTO user(id) VALUES (?)", user);
                for (long item = SELLER; item <= EMPTY + 5; item++) {
                    jdbc.update("INSERT INTO item(id,seller_id,status) VALUES (?,?,'on_sale')", item, item == EMPTY + 5 ? OTHER : SELLER);
                }
                check(service.findPendingTradeItemIds(EMPTY).isEmpty(), "empty seller");
                insert(repository, SELLER + 2, SELLER, OrderStatus.PENDING_TRADE);
                insert(repository, SELLER, SELLER, OrderStatus.PENDING_TRADE);
                insert(repository, SELLER + 2, SELLER, OrderStatus.PENDING_TRADE);
                insert(repository, EMPTY + 5, OTHER, OrderStatus.PENDING_TRADE);
                int offset = 3;
                for (var status : OrderStatus.values()) {
                    if (status != OrderStatus.PENDING_TRADE) insert(repository, SELLER + offset++, SELLER, status);
                }
                check(service.findPendingTradeItemIds(SELLER).equals(List.of(SELLER, SELLER + 2)), "seller, five statuses, distinct and ascending");
                check(service.findPendingTradeItemIds(OTHER).equals(List.of(EMPTY + 5)), "different seller");
                check(service.findPendingTradeItemIds(EMPTY).isEmpty(), "no matches");
            } finally { tx.setRollbackOnly(); }
        });
        check(jdbc.queryForObject("SELECT COUNT(*) FROM user WHERE id IN (?,?,?)", Long.class, SELLER, OTHER, EMPTY) == 0, "fixture users rolled back");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id BETWEEN ? AND ?", Long.class, SELLER, EMPTY + 5) == 0, "fixture items rolled back");
        check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE seller_id IN (?,?)", Long.class, SELLER, OTHER) == 0, "fixture orders rolled back");
        System.out.println("PendingTradeItemsCheck: " + checks + " checks passed");
    }
    private static void insert(TradeOrderRepository repository, long item, long seller, OrderStatus status) {
        var order = new TradeOrder();
        order.setItemId(item); order.setBuyerId(2L); order.setSellerId(seller); order.setStatus(status);
        order.setItemTitleSnapshot("test"); order.setItemPriceSnapshot(new BigDecimal("1.00")); order.setItemCoverSnapshot("");
        order.setAppointTime(LocalDateTime.of(2030, 1, 1, 12, 0)); order.setAppointPlace("test");
        repository.insert(order);
    }
}
