import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Isolated MySQL collaboration checks; no production mock beans. */
public final class OrderCollaborationCheck {
    private static final List<Long> ORDER_IDS = new ArrayList<>();
    private static final long ITEM = 301;
    private static int checks;

    public static void main(String[] args) throws Exception {
        String url = required("DB_URL"), user = required("DB_USERNAME"), password = required("DB_PASSWORD");
        if (!url.startsWith("jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev")) {
            throw new IllegalArgumentException("Only the isolated M04 database is allowed");
        }
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(
                CampusMarketApplication.class, OrderHttpCheck.MockDependencies.class)
                .properties("spring.datasource.url=" + url, "spring.datasource.username=" + user,
                        "spring.datasource.password=" + password, "logging.level.root=ERROR")
                .run("--server.port=0", "--m04.order.enabled=true",
                        "--m04.order.auto-complete.initial-delay-ms=3600000")) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            TradeOrderRepository orders = context.getBean(TradeOrderRepository.class);
            OrderModuleCollaborationService collaboration = context.getBean(OrderModuleCollaborationService.class);
            TransactionTemplate tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
            check(jdbc.queryForObject("SELECT COUNT(*) FROM trade_order", Long.class) == 0L, "test DB orders empty");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM item WHERE id=?", Long.class, ITEM) == 0L,
                    "test item ID free");
            jdbc.update("INSERT INTO item(id,seller_id,status) VALUES (?,1,'on_sale')", ITEM);
            try {
                long pending1 = insert(orders, OrderStatus.PENDING_CONFIRM);
                long pending2 = insert(orders, OrderStatus.PENDING_CONFIRM);
                long trading = insert(orders, OrderStatus.PENDING_TRADE);
                long completed = insert(orders, OrderStatus.COMPLETED);
                long rejected = insert(orders, OrderStatus.REJECTED);
                long cancelled = insert(orders, OrderStatus.CANCELLED);
                check(collaboration.findOrderFact(pending1).orElseThrow().status() == OrderStatus.PENDING_CONFIRM,
                        "D fact pending status");
                var fact = collaboration.findOrderFact(completed).orElseThrow();
                check(fact.status() == OrderStatus.COMPLETED && fact.buyerId() == 2
                        && fact.sellerId() == 1 && fact.completedAt() != null, "D completed fact fields");
                check(collaboration.findOrderFact(Long.MAX_VALUE).isEmpty(), "D missing order");
                try {
                    collaboration.closePendingForOffShelf(ITEM);
                    throw new AssertionError("transaction guard missing");
                } catch (IllegalStateException expected) { checks++; }
                try {
                    tx.executeWithoutResult(status -> {
                        lockItem(jdbc);
                        jdbc.update("UPDATE item SET status='off_shelf' WHERE id=?", ITEM);
                        check(collaboration.closePendingForOffShelf(ITEM) == 2, "B closes two pending");
                        throw new ExpectedRollback();
                    });
                    throw new AssertionError("rollback expected");
                } catch (ExpectedRollback expected) { checks++; }
                check("on_sale".equals(itemStatus(jdbc)) && countStatus(jdbc,"pending_confirm") == 2,
                        "B item and orders rolled back together");
                tx.executeWithoutResult(status -> {
                    lockItem(jdbc);
                    jdbc.update("UPDATE item SET status='off_shelf' WHERE id=?", ITEM);
                    check(collaboration.closePendingForOffShelf(ITEM) == 2, "B closes pending only");
                });
                check("off_shelf".equals(itemStatus(jdbc)) && countStatus(jdbc,"cancelled") == 3,
                        "B withdrawal committed");
                check(orders.findById(pending1).orElseThrow().getCancelBy().getValue().equals("system")
                        && orders.findById(pending2).orElseThrow().getCancelBy().getValue().equals("system"),
                        "system cancellation source");
                check(orders.findById(trading).orElseThrow().getStatus() == OrderStatus.PENDING_TRADE
                        && orders.findById(completed).orElseThrow().getStatus() == OrderStatus.COMPLETED
                        && orders.findById(rejected).orElseThrow().getStatus() == OrderStatus.REJECTED
                        && orders.findById(cancelled).orElseThrow().getStatus() == OrderStatus.CANCELLED,
                        "trading and terminal orders protected");
                tx.executeWithoutResult(status -> {
                    lockItem(jdbc);
                    check(collaboration.closePendingForOffShelf(ITEM) == 0, "repeat withdrawal idempotent");
                });
                check(collaboration.findOrderFact(pending1).orElseThrow().status() == OrderStatus.CANCELLED,
                        "D fact sees updated status");
                System.out.println("PASS: " + checks + " M04 B/D collaboration MySQL checks");
            } finally {
                for (Long id : ORDER_IDS) jdbc.update("DELETE FROM trade_order WHERE id=?", id);
                jdbc.update("DELETE FROM item WHERE id=?", ITEM);
            }
        }
    }

    private static long insert(TradeOrderRepository orders, OrderStatus status) {
        TradeOrder order = new TradeOrder();
        order.setItemTitleSnapshot("测试商品"); order.setItemPriceSnapshot(new java.math.BigDecimal("12.50")); order.setItemCoverSnapshot("/uploads/test.jpg");
        order.setItemId(ITEM); order.setBuyerId(2L); order.setSellerId(1L);
        order.setStatus(status); order.setAppointTime(LocalDateTime.of(2026, 12, 20, 12, 0));
        order.setAppointPlace("Library");
        if (status == OrderStatus.COMPLETED) order.setCompletedAt(LocalDateTime.of(2026, 12, 13, 10, 0));
        long id = orders.insert(order); ORDER_IDS.add(id); return id;
    }
    private static void lockItem(JdbcTemplate jdbc) {
        jdbc.queryForObject("SELECT id FROM item WHERE id=? FOR UPDATE", Long.class, ITEM);
    }
    private static String itemStatus(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT status FROM item WHERE id=?", String.class, ITEM);
    }
    private static long countStatus(JdbcTemplate jdbc, String state) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM trade_order WHERE item_id=? AND status=?",
                Long.class, ITEM, state);
    }
    private static void check(boolean yes, String label) {
        if (!yes) throw new AssertionError(label);
        checks++;
    }
    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
    private static final class ExpectedRollback extends RuntimeException {}
}
