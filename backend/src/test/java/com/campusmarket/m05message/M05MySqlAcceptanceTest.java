package com.campusmarket.m05message;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import com.campusmarket.m05message.service.OrderNoticeCommand;
import com.campusmarket.m05message.service.OrderNoticeEventType;
import org.junit.jupiter.api.Test;

@EnabledIfEnvironmentVariable(named="M05_MYSQL_ACCEPTANCE",matches="true")
@SpringBootTest(properties={"spring.sql.init.mode=never","m01.mock-mail-enabled=true","m01.smtp.enabled=false",
        "m05.dev-items-enabled=false","m01.mock-mailbox-dir=./target/m05-mysql-mailbox"})
@ActiveProfiles("dev") @AutoConfigureMockMvc @Import(MessageAcceptance.Support.class)
class M05MySqlAcceptanceTest extends MessageAcceptance {
    @Override void validateDatabase() throws Exception {
        try(var connection=jdbc.getDataSource().getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("MySQL");
            assertThat(connection.getCatalog()).isEqualTo("campus_market");
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:mysql://127.0.0.1:3306/campus_market");
        }
    }
    /** Explicit browser fixture: invokes the trusted Java contract and retains only synthetic notices. */
    @Test void seedBrowserOrderNotices() throws Exception {
        JsonNode fixture=json.readTree(Files.readAllBytes(Path.of("target/m05-browser-fixtures.json")));
        long buyerId=fixture.path("buyerId").asLong(-1), sellerId=fixture.path("sellerId").asLong(-1), fixtureItem=fixture.path("itemId").asLong(-1);
        assertThat(accounts.find(buyerId)).as("synthetic buyer fixture").isPresent();
        assertThat(accounts.find(sellerId)).as("synthetic seller fixture").isPresent();
        assertThat(fixtureItem).isEqualTo(90005001L);
        items.data.put(fixtureItem,new com.campusmarket.m05message.service.ItemMessagingQuery.Item(fixtureItem,sellerId,"Synthetic textbook","on_sale", "/uploads/avatars/"+sellerId+"/m05-synthetic-book.png",new java.math.BigDecimal("35.50")));
        long orderId=913000000000000000L;
        var created=new OrderNoticeCommand(orderId,fixtureItem,buyerId,sellerId,sellerId,OrderNoticeEventType.ORDER_CREATED);
        var accepted=new OrderNoticeCommand(orderId+1,fixtureItem,buyerId,sellerId,buyerId,OrderNoticeEventType.ORDER_ACCEPTED);
        var completeBuyer=new OrderNoticeCommand(orderId+2,fixtureItem,buyerId,sellerId,buyerId,OrderNoticeEventType.ORDER_COMPLETED);
        var completeSeller=new OrderNoticeCommand(orderId+2,fixtureItem,buyerId,sellerId,sellerId,OrderNoticeEventType.ORDER_COMPLETED);
        long createdConversation=transaction.execute(status->orderNotices.sendOrderNotice(created));
        long acceptedConversation=transaction.execute(status->orderNotices.sendOrderNotice(accepted));
        assertThat((Long)transaction.execute(status->orderNotices.sendOrderNotice(accepted))).isEqualTo(acceptedConversation);
        long completedConversation=transaction.execute(status->orderNotices.sendOrderNotice(completeBuyer));
        assertThat((Long)transaction.execute(status->orderNotices.sendOrderNotice(completeSeller))).isEqualTo(completedConversation);
        assertThat(createdConversation).isEqualTo(acceptedConversation).isEqualTo(completedConversation);
        var expectedKeys=List.of(
                "order:"+orderId+":ORDER_CREATED:"+sellerId,
                "order:"+(orderId+1)+":ORDER_ACCEPTED:"+buyerId,
                "order:"+(orderId+2)+":ORDER_COMPLETED:"+buyerId,
                "order:"+(orderId+2)+":ORDER_COMPLETED:"+sellerId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE event_key IN (?,?,?,?)",Integer.class,
                expectedKeys.get(0),expectedKeys.get(1),expectedKeys.get(2),expectedKeys.get(3))).isEqualTo(4);
        System.out.println("Synthetic notification fixture ready; conversationId="+createdConversation+", buyerId="+buyerId+", sellerId="+sellerId+", itemId="+fixtureItem);
    }

}
