package com.campusmarket.m05message;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m05message.controller.ConversationEligibilityController;
import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m05message.service.ConversationEligibilityService;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import com.campusmarket.m05message.service.M05Exception;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

class ConversationEligibilityControllerTest {
    private final FakeCurrent current = new FakeCurrent();
    private final FakeItems items = new FakeItems();
    private final FakeUsers users = new FakeUsers();
    private final JdbcTemplate jdbc;
    private final ConversationEligibilityController controller;

    ConversationEligibilityControllerTest() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:eligibility-http;MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        controller = new ConversationEligibilityController(current, items, users,
                new ConversationEligibilityService(items, new MessageRepository(jdbc)));
    }

    @BeforeEach void prepare() {
        jdbc.execute("DROP TABLE IF EXISTS conversation");
        jdbc.execute("CREATE TABLE conversation(item_id BIGINT,buyer_id BIGINT,seller_id BIGINT)");
        jdbc.update("INSERT INTO conversation VALUES(31,12,8)");
        current.actor = 12;
        current.failure = null;
        items.data.clear();
        items.data.put(31L, new ItemMessagingQuery.Item(31, 8, "synthetic", "on_sale"));
        users.sellerStatus = "active";
    }

    @Test void existingBuyerConversationAndActiveSellerAllowOrder() {
        var data = controller.mine(31).data();
        assertThat(data.itemId()).isEqualTo(31);
        assertThat(data.hasConversation()).isTrue();
        assertThat(data.canOrder()).isTrue();
    }

    @Test void noConversationSoldItemSellerAndBannedSellerCannotOrder() {
        current.actor = 13;
        assertThat(controller.mine(31).data().hasConversation()).isFalse();
        current.actor = 8;
        assertThat(controller.mine(31).data().hasConversation()).isFalse();
        current.actor = 12;
        items.data.put(31L, new ItemMessagingQuery.Item(31, 8, "synthetic", "sold"));
        assertThat(controller.mine(31).data().hasConversation()).isTrue();
        assertThat(controller.mine(31).data().canOrder()).isFalse();
        items.data.put(31L, new ItemMessagingQuery.Item(31, 8, "synthetic", "on_sale"));
        users.sellerStatus = "banned";
        assertThat(controller.mine(31).data().canOrder()).isFalse();
    }

    @Test void invalidAndMissingItemUseExistingErrorCodes() {
        assertThatThrownBy(() -> controller.mine(0)).isInstanceOfSatisfying(M05Exception.class,
                e -> assertThat(e.code()).isEqualTo("INVALID_INPUT"));
        assertThatThrownBy(() -> controller.mine(99)).isInstanceOfSatisfying(M05Exception.class,
                e -> assertThat(e.code()).isEqualTo("ITEM_NOT_FOUND"));
    }

    @Test void missingOrBannedIdentityIsRejectedBeforeItemLookup() {
        current.failure = new M01Exception(401, "SESSION_EXPIRED", "请先登录");
        assertThatThrownBy(() -> controller.mine(31)).isInstanceOfSatisfying(M01Exception.class,
                e -> assertThat(e.code()).isEqualTo("SESSION_EXPIRED"));
        current.failure = new M01Exception(403, "ACCOUNT_BANNED", "账号已被封禁");
        assertThatThrownBy(() -> controller.mine(31)).isInstanceOfSatisfying(M01Exception.class,
                e -> assertThat(e.code()).isEqualTo("ACCOUNT_BANNED"));
    }

    private static final class FakeCurrent extends CurrentUserService {
        long actor;
        M01Exception failure;
        FakeCurrent() { super(null); }
        @Override public long requireCurrentUserId() {
            if (failure != null) throw failure;
            return actor;
        }
    }

    private static final class FakeItems implements ItemMessagingQuery {
        final Map<Long, Item> data = new ConcurrentHashMap<>();
        @Override public Item find(long itemId) { return data.get(itemId); }
        @Override public Item lock(long itemId) { return find(itemId); }
    }

    private static final class FakeUsers extends UserDirectoryService {
        String sellerStatus;
        FakeUsers() { super(null); }
        @Override public User find(long id) {
            return id == 8 ? new User(8, "synthetic seller", null, sellerStatus) : null;
        }
    }
}
