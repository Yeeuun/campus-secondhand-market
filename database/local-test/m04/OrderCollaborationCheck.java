import com.campusmarket.CampusMarketApplication;
import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.CancelBy;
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
                long adminPending = insert(orders, OrderStatus.PENDING_CONFIRM);
                long adminEligible = insert(orders, OrderStatus.PENDING_TRADE);
                long adminSellerBlocked = insert(orders, OrderStatus.PENDING_TRADE);
                long adminItemBlocked = insert(orders, OrderStatus.PENDING_TRADE);
                long adminOffShelf = insert(orders, OrderStatus.PENDING_TRADE);
                long adminRollback = insert(orders, OrderStatus.PENDING_TRADE);
                check(collaboration.findOrderFact(pending1).orElseThrow().status() == OrderStatus.PENDING_CONFIRM,
                        "D fact pending status");
                var fact = collaboration.findOrderFact(completed).orElseThrow();
                check(fact.status() == OrderStatus.COMPLETED && fact.buyerId() == 2
                        && fact.sellerId() == 1 && fact.completedAt() != null, "D completed fact fields");
                check(collaboration.findOrderFact(Long.MAX_VALUE).isEmpty(), "D missing order");

                collaboration.cancelByAdmin(adminPending, "E 模块确认的违规申请");
                TradeOrder pendingCancelled = orders.findById(adminPending).orElseThrow();
                check("on_sale".equals(itemStatus(jdbc)) && pendingCancelled.getStatus() == OrderStatus.CANCELLED,
                        "admin cancels pending confirmation without item change");
                check(pendingCancelled.getCancelBy() == CancelBy.ADMIN
                        && "E 模块确认的违规申请".equals(pendingCancelled.getCancelReason())
                        && pendingCancelled.getCancelledAt() != null, "admin cancellation metadata persisted");
                check(noticeTotal(jdbc, adminPending, "ADMIN_CANCELLED") == 2,
                        "admin cancellation notifies both participants once");
                expectInvalidAdminReason(collaboration, adminEligible, " ");
                expectInvalidAdminReason(collaboration, adminEligible, "x".repeat(201));

                jdbc.update("UPDATE item SET status='sold' WHERE id=?", ITEM);
                collaboration.cancelByAdmin(adminEligible, "可恢复商品");
                check("on_sale".equals(itemStatus(jdbc))
                        && orders.findById(adminEligible).orElseThrow().getStatus() == OrderStatus.CANCELLED,
                        "eligible seller and item restore after admin cancellation");
                check(noticeTotal(jdbc, adminEligible, "ADMIN_CANCELLED") == 2,
                        "pending-trade admin cancellation notifies both participants");

                jdbc.update("UPDATE item SET status='sold' WHERE id=?", ITEM);
                OrderHttpCheck.ADMIN_RESTORE_BLOCKED_SELLERS.add(1L);
                try { collaboration.cancelByAdmin(adminSellerBlocked, "卖家账号不可恢复"); }
                finally { OrderHttpCheck.ADMIN_RESTORE_BLOCKED_SELLERS.remove(1L); }
                check("sold".equals(itemStatus(jdbc))
                        && orders.findById(adminSellerBlocked).orElseThrow().getStatus() == OrderStatus.CANCELLED,
                        "inactive seller policy keeps item unavailable");

                jdbc.update("UPDATE item SET status='sold' WHERE id=?", ITEM);
                OrderHttpCheck.ADMIN_RESTORE_BLOCKED_ITEMS.add(ITEM);
                try { collaboration.cancelByAdmin(adminItemBlocked, "商品违规复核中"); }
                finally { OrderHttpCheck.ADMIN_RESTORE_BLOCKED_ITEMS.remove(ITEM); }
                check("sold".equals(itemStatus(jdbc))
                        && orders.findById(adminItemBlocked).orElseThrow().getStatus() == OrderStatus.CANCELLED,
                        "moderation policy keeps item unavailable");

                jdbc.update("UPDATE item SET status='off_shelf' WHERE id=?", ITEM);
                collaboration.cancelByAdmin(adminOffShelf, "商品已违规下架");
                check("off_shelf".equals(itemStatus(jdbc))
                        && orders.findById(adminOffShelf).orElseThrow().getStatus() == OrderStatus.CANCELLED,
                        "off-shelf item is not restored by admin cancellation");

                for (long terminal : List.of(completed, rejected, cancelled)) {
                    try { collaboration.cancelByAdmin(terminal, "不能覆盖终态"); throw new AssertionError("terminal order cancelled"); }
                    catch (com.campusmarket.m04order.service.OrderApplicationService.OrderConflictException expected) { checks++; }
                }
                TradeOrder originalCancelled = orders.findById(cancelled).orElseThrow();
                check(originalCancelled.getCancelBy() == CancelBy.BUYER
                        && "原有原因".equals(originalCancelled.getCancelReason())
                        && originalCancelled.getCancelledAt() != null, "repeated admin operation preserves cancellation metadata");
                check(orders.findById(completed).orElseThrow().getCancelBy() == null
                        && orders.findById(rejected).orElseThrow().getCancelledAt() == null,
                        "completed and rejected orders have no cancellation metadata");

                jdbc.update("UPDATE item SET status='sold' WHERE id=?", ITEM);
                try {
                    tx.executeWithoutResult(status -> {
                        collaboration.cancelByAdmin(adminRollback, "触发回滚");
                        throw new ExpectedRollback();
                    });
                    throw new AssertionError("admin cancellation rollback expected");
                } catch (ExpectedRollback expected) { checks++; }
                TradeOrder rolledBack = orders.findById(adminRollback).orElseThrow();
                check("sold".equals(itemStatus(jdbc)) && rolledBack.getStatus() == OrderStatus.PENDING_TRADE
                        && rolledBack.getCancelBy() == null && rolledBack.getCancelReason() == null
                        && rolledBack.getCancelledAt() == null, "admin cancellation and item restore roll back together");
                jdbc.update("UPDATE item SET status='on_sale' WHERE id=?", ITEM);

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
                check(noticeTotal(jdbc,pending1,"ITEM_OFF_SHELF_CLOSED") == 0
                        && noticeTotal(jdbc,pending2,"ITEM_OFF_SHELF_CLOSED") == 0,
                        "rolled-back off-shelf closure commits no notices");
                tx.executeWithoutResult(status -> {
                    lockItem(jdbc);
                    jdbc.update("UPDATE item SET status='off_shelf' WHERE id=?", ITEM);
                    check(collaboration.closePendingForOffShelf(ITEM) == 2, "B closes pending only");
                });
                check("off_shelf".equals(itemStatus(jdbc)) && countStatus(jdbc,"pending_confirm") == 0,
                        "B withdrawal committed");
                TradeOrder offShelfOne = orders.findById(pending1).orElseThrow();
                TradeOrder offShelfTwo = orders.findById(pending2).orElseThrow();
                check(offShelfOne.getCancelBy() == CancelBy.SYSTEM && offShelfTwo.getCancelBy() == CancelBy.SYSTEM
                        && "商品已下架".equals(offShelfOne.getCancelReason())
                        && offShelfOne.getCancelledAt() != null && offShelfTwo.getCancelledAt() != null,
                        "off-shelf closure persists system cancellation metadata");
                check(noticeCount(jdbc,pending1,"ITEM_OFF_SHELF_CLOSED",2) == 1
                        && noticeCount(jdbc,pending2,"ITEM_OFF_SHELF_CLOSED",2) == 1,
                        "off-shelf sends one notice to each changed order buyer");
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
                check(noticeCount(jdbc,pending1,"ITEM_OFF_SHELF_CLOSED",2) == 1,
                        "repeated off-shelf close does not duplicate notice");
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
        if (status == OrderStatus.CANCELLED) {
            order.setCancelBy(CancelBy.BUYER);
            order.setCancelReason("原有原因");
            order.setCancelledAt(LocalDateTime.of(2026, 12, 13, 9, 0));
        }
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
    private static long noticeTotal(JdbcTemplate jdbc,long order,String event) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=?",
                Long.class,order,event);
    }
    private static long noticeCount(JdbcTemplate jdbc,long order,String event,long recipient) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM m04_test_order_notice WHERE order_id=? AND event_type=? AND recipient_id=?",
                Long.class,order,event,recipient);
    }
    private static void expectInvalidAdminReason(OrderModuleCollaborationService service, long orderId, String reason) {
        try { service.cancelByAdmin(orderId, reason); throw new AssertionError("invalid admin reason accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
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
