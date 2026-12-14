package com.campusmarket.m05message;

import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;

class ConversationEligibilityServiceTest {
    private final JdbcTemplate jdbc;
    private final MessageRepository messages;
    private final FakeItems items = new FakeItems();
    private final ConversationEligibilityService eligibility;

    ConversationEligibilityServiceTest() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:eligibility;MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        messages = new MessageRepository(jdbc);
        eligibility = new ConversationEligibilityService(items, messages);
    }

    @BeforeEach void prepare() {
        jdbc.execute("DROP TABLE IF EXISTS conversation");
        jdbc.execute("CREATE TABLE conversation (item_id BIGINT NOT NULL, buyer_id BIGINT NOT NULL, seller_id BIGINT NOT NULL)");
        jdbc.update("INSERT INTO conversation(item_id,buyer_id,seller_id) VALUES(31,12,8)");
        items.data.clear();
        items.data.put(31L, new ItemMessagingQuery.Item(31, 8, "synthetic", "sold", null, new BigDecimal("25.00")));
    }

    @Test void exactTupleRequiresRealItemSellerAndExistingConversation() {
        assertThat(eligibility.hasPriorConversation(31, 12, 8)).isTrue();
        assertThat(eligibility.hasPriorConversation(31, 12, 9)).isFalse();
        assertThat(eligibility.hasPriorConversation(31, 13, 8)).isFalse();
    }

    @Test void participantCheckUsesCurrentSellerAndExistingConversation() {
        assertThat(eligibility.isParticipant(31, 12)).isTrue();
        assertThat(eligibility.isParticipant(31, 8)).isTrue();
        assertThat(eligibility.isParticipant(31, 13)).isFalse();
    }

    @Test void invalidIdsAndSelfTradeAreDenied() {
        assertThat(eligibility.hasPriorConversation(31, 8, 8)).isFalse();
        assertThat(eligibility.hasPriorConversation(0, 12, 8)).isFalse();
        assertThat(eligibility.isParticipant(31, 0)).isFalse();
    }

    private static final class FakeItems implements ItemMessagingQuery {
        private final Map<Long, Item> data = new ConcurrentHashMap<>();
        @Override public Item find(long itemId) { return data.get(itemId); }
        @Override public Item lock(long itemId) { return find(itemId); }
    }
}
