import com.campusmarket.CampusMarketApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Persistent browser test server. Test-only A/B adapters remain outside src/main. */
public final class OrderBrowserServer {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL");
        if (url == null || !url.matches("jdbc:mysql://127\\.0\\.0\\.1:3306/campus_market_m04_dev(?:\\?.*)?")) {
            throw new IllegalArgumentException("Use only local campus_market_m04_dev");
        }
        for (long item = 301; item <= 305; item++) {
            for (long buyer : new long[]{2, 3}) {
                OrderHttpCheck.CONVERSATIONS.add(new OrderHttpCheck.Conversation(item, buyer, 1));
            }
        }
        ConfigurableApplicationContext context = new SpringApplicationBuilder(
                CampusMarketApplication.class, OrderHttpCheck.MockDependencies.class)
                .properties("spring.datasource.url=" + url,
                        "spring.datasource.username=" + System.getenv("DB_USERNAME"),
                        "spring.datasource.password=" + System.getenv("DB_PASSWORD"))
                .run("--server.address=127.0.0.1", "--server.port=8080", "--m04.order.enabled=true");
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        if (!"campus_market_m04_dev".equals(jdbc.queryForObject("SELECT DATABASE()", String.class))) {
            context.close();
            throw new IllegalStateException("Unexpected database");
        }
        System.out.println("M04_BROWSER_TEST_READY");
        Thread.currentThread().join();
    }
}
