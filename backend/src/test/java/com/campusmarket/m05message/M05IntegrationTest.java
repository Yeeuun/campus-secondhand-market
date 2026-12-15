package com.campusmarket.m05message;

import com.campusmarket.m05message.repository.MessageRepository;
import com.campusmarket.m05message.service.OrderNoticeCommand;
import com.campusmarket.m05message.service.OrderNoticeEventType;
import com.campusmarket.m05message.service.M05Exception;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:m05;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql","m05.dev-items-enabled=false"})
@ActiveProfiles("test") @AutoConfigureMockMvc
@Import(MessageAcceptance.Support.class)
@ContextConfiguration(initializers=M05IntegrationTest.H2Guard.class)
class M05IntegrationTest extends MessageAcceptance {
    @MockitoSpyBean MessageRepository batchRepository;
    private OrderNoticeCommand notice(long order, long buyerId, long recipient, OrderNoticeEventType type) {
        return new OrderNoticeCommand(order,itemId,buyerId,seller.id(),recipient,type);
    }

    @Test void batchRequiresExistingConversationsAndValidatesBeforeWriting() {
        var command = notice(9001,buyer.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED);
        assertThatThrownBy(() -> orderNotices.sendOrderNotices(List.of(command)))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThatThrownBy(() -> transaction.execute(status -> orderNotices.sendOrderNotices(List.of(command))))
                .isInstanceOfSatisfying(M05Exception.class,e -> assertThat(e.code()).isEqualTo("CONVERSATION_REQUIRED"));
        long id = conversation();
        var invalid = notice(0,buyer.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED);
        assertThatThrownBy(() -> transaction.execute(status -> orderNotices.sendOrderNotices(List.of(command,invalid))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transaction.execute(status -> orderNotices.sendOrderNotices(java.util.Arrays.asList(command,null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=?",Integer.class,id)).isZero();
    }

    @Test void batchLocksConversationsInIdOrderAndPreservesRecipientPrivacy() {
        long first = conversation();
        as(other); long second = messages.create(itemId).id();
        state("off_shelf");
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=?",seller.id());
        var toSeller = notice(9002,buyer.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED);
        var toOther = notice(9003,other.id(),other.id(),OrderNoticeEventType.ORDER_ACCEPTED);
        var ids = transaction.execute(status -> orderNotices.sendOrderNotices(List.of(toOther,toSeller,toSeller)));
        assertThat(ids).containsExactly(second,first,first);
        List<Long> repeated = transaction.execute(status -> orderNotices.sendOrderNotices(List.of(toOther,toSeller)));
        assertThat(repeated).containsExactly(second,first);
        var order = inOrder(batchRepository);
        order.verify(batchRepository).lock(first);
        order.verify(batchRepository).lock(second);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE msg_type='system_notice' AND conversation_id IN (?,?)",Integer.class,first,second)).isEqualTo(2);
        assertThat(batchRepository.unread(batchRepository.find(first),seller.id())).isEqualTo(1);
        assertThat(batchRepository.unread(batchRepository.find(first),buyer.id())).isZero();
        as(buyer); assertThat(messages.history(first,null,null,30).items()).isEmpty();
        as(other); assertThat(messages.history(second,null,null,30).items()).hasSize(1);
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
    }

    @Test void batchFailureRollsBackEarlierNotice() {
        long first = conversation();
        as(other); long second = messages.create(itemId).id();
        var one = notice(9004,buyer.id(),buyer.id(),OrderNoticeEventType.ORDER_ACCEPTED);
        var two = notice(9005,other.id(),other.id(),OrderNoticeEventType.ORDER_ACCEPTED);
        doThrow(new DataAccessResourceFailureException("synthetic failure")).when(batchRepository)
                .notice(eq(second),eq(other.id()),anyString(),anyString(),any());
        assertThatThrownBy(() -> transaction.execute(status -> orderNotices.sendOrderNotices(List.of(two,one))))
                .isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id IN (?,?)",Integer.class,first,second)).isZero();
    }
    static class H2Guard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        public void initialize(ConfigurableApplicationContext context) {
            if(!context.getEnvironment().getProperty("spring.datasource.url","").startsWith("jdbc:h2:mem:"))
                throw new IllegalStateException("M05 isolated tests require H2 memory database");
        }
    }
}
