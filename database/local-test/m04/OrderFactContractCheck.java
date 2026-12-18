import com.campusmarket.m04order.entity.OrderStatus;
import com.campusmarket.m04order.entity.TradeOrder;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import com.campusmarket.m04order.service.OrderModuleCollaborationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Standalone contract check: no database connection or Spring application context. */
public class OrderFactContractCheck {
    private static int checks;
    private static void check(boolean value) { if (!value) throw new AssertionError("check " + checks); checks++; }
    private static void fails(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); throw new AssertionError("expected " + type); }
        catch (RuntimeException e) { check(type.isInstance(e)); }
    }
    static class Repository extends TradeOrderRepository {
        TradeOrder order;
        int locked, unlocked;
        Repository() { super(null); }
        @Override public Optional<TradeOrder> findById(long id) { unlocked++; return Optional.ofNullable(order); }
        @Override public Optional<TradeOrder> findByIdForUpdate(long id) { locked++; return Optional.ofNullable(order); }
    }
    static class CapturingJdbc extends JdbcTemplate {
        String sql;
        Object[] args;
        OrderStatus status;
        LocalDateTime completedAt;
        @Override public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            this.sql = sql; this.args = args;
            if (status == null) return List.of();
            var row = (java.sql.ResultSet) java.lang.reflect.Proxy.newProxyInstance(
                    getClass().getClassLoader(), new Class<?>[]{java.sql.ResultSet.class}, (proxy, method, values) -> {
                        String column = (String) values[0];
                        return switch (method.getName()) {
                            case "getLong" -> switch (column) { case "id" -> 1L; case "item_id" -> 2L;
                                case "buyer_id" -> 3L; case "seller_id" -> 4L; default -> 0L; };
                            case "getString" -> column.equals("status") ? status.getValue() : null;
                            case "getObject" -> column.equals("completed_at") ? completedAt : null;
                            case "getBigDecimal" -> null;
                            default -> throw new AssertionError(method.getName());
                        };
                    });
            try { return List.of(mapper.mapRow(row, 0)); }
            catch (java.sql.SQLException e) { throw new AssertionError(e); }
        }
    }
    public static void main(String[] args) {
        var repository = new Repository();
        var service = new OrderModuleCollaborationService(repository, null, null, null, null);
        fails(IllegalArgumentException.class, () -> service.findOrderFactForUpdate(0));
        fails(IllegalStateException.class, () -> service.findOrderFactForUpdate(1));
        check(repository.locked == 0);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
            fails(IllegalStateException.class, () -> service.findOrderFactForUpdate(1));
            check(repository.locked == 0);
            TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
            check(service.findOrderFactForUpdate(99).isEmpty());
            var time = LocalDateTime.of(2026, 12, 13, 10, 30);
            for (var status : OrderStatus.values()) {
                var order = new TradeOrder();
                order.setId(1L); order.setItemId(2L); order.setBuyerId(3L); order.setSellerId(4L);
                order.setStatus(status); order.setCompletedAt(status == OrderStatus.COMPLETED ? time : null);
                repository.order = order;
                var fact = service.findOrderFactForUpdate(1).orElseThrow();
                check(fact.orderId() == 1 && fact.itemId() == 2 && fact.buyerId() == 3 && fact.sellerId() == 4);
                check(fact.status() == status && java.util.Objects.equals(fact.completedAt(), order.getCompletedAt()));
                check(service.findOrderFact(1).orElseThrow().equals(fact));
            }
            check(repository.locked == 6 && repository.unlocked == 5);
            var jdbc = new CapturingJdbc();
            check(new TradeOrderRepository(jdbc).findByIdForUpdate(42).isEmpty());
            check(jdbc.sql.matches("(?is)^SELECT .+ FROM trade_order WHERE id = \\? FOR UPDATE$"));
            check(jdbc.args.length == 1 && jdbc.args[0].equals(42L));
            var jdbcService = new OrderModuleCollaborationService(new TradeOrderRepository(jdbc), null, null, null);
            for (var status : OrderStatus.values()) {
                jdbc.status = status;
                jdbc.completedAt = status == OrderStatus.COMPLETED ? time : null;
                var fact = jdbcService.findOrderFactForUpdate(1).orElseThrow();
                check(fact.orderId() == 1 && fact.itemId() == 2 && fact.buyerId() == 3 && fact.sellerId() == 4);
                check(fact.status() == status && java.util.Objects.equals(fact.completedAt(), jdbc.completedAt));
            }
        } finally {
            TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        System.out.println("OrderFactContractCheck: " + checks + " checks passed");
    }
}
