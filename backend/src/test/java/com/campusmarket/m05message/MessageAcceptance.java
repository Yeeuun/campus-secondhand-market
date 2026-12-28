package com.campusmarket.m05message;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.*;
import com.campusmarket.m05message.service.*;
import com.campusmarket.m05message.repository.MessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

/** Shared executable requirements; all test records are uniquely named and retained. */
abstract class MessageAcceptance {
    @TestConfiguration static class Support {
        @Bean @Primary FakeItems fakeItems() { return new FakeItems(); }
    }
    static class FakeItems implements ItemMessagingQuery {
        final Map<Long,Item> data=new ConcurrentHashMap<>();
        public Item find(long id) { return data.get(id); }
        public Item lock(long id) { return find(id); }
    }
    static final AtomicLong ITEM_IDS=new AtomicLong(System.currentTimeMillis());
    @Autowired MessageService messages;
    @Autowired OrderNotificationService notifications;
    @Autowired OrderNoticeService orderNotices;
    @Autowired org.springframework.transaction.support.TransactionTemplate transaction;
    @Autowired AccountRepository accounts;
    @Autowired AccountStatusService statuses;
    @Autowired FakeItems items;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    Account buyer,seller,other; long itemId;
    void validateDatabase() throws Exception {}
    @BeforeEach void records() throws Exception {
        validateDatabase();
        buyer=account(); seller=account(); other=account(); itemId=ITEM_IDS.incrementAndGet(); state("on_sale"); as(buyer);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    Account account() { return accounts.create("m05-it-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now()); }
    void state(String state) { items.data.put(itemId,new ItemMessagingQuery.Item(itemId,seller.id(),"合成测试教材",state)); }
    UsernamePasswordAuthenticationToken token(Account account) { return new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(account.id()),null,List.of()); }
    void as(Account account) { SecurityContextHolder.getContext().setAuthentication(token(account)); }
    long conversation() { as(buyer); return messages.create(itemId).id(); }
    void code(Runnable action,String code) { assertThatThrownBy(action::run).isInstanceOfSatisfying(M05Exception.class,e->assertThat(e.code()).isEqualTo(code)); }

    @Test void anonymousAndCsrfAreEnforced() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get("/api/v1/conversations")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/conversations").with(authentication(token(buyer))).contentType("application/json").content("{\"itemId\":"+itemId+"}")).andExpect(status().isForbidden());
    }
    @Test void createReuseAndSelfConsultation() {
        long id=conversation(); assertThat(messages.create(itemId).id()).isEqualTo(id);
        as(seller); code(()->messages.create(itemId),"SELF_CONVERSATION");
    }
    @Test void v11ProductCardAndBuyerEligibilityUseTrustedIds() {
        items.data.put(itemId,new ItemMessagingQuery.Item(itemId,seller.id(),"合成教材","on_sale","/uploads/items/synthetic.png",new java.math.BigDecimal("35.50")));
        long id=conversation(); var buyerView=messages.history(id,null,null,30).conversation();
        assertThat(buyerView.buyer()).isTrue(); assertThat(buyerView.itemPrice()).isEqualByComparingTo("35.50");
        assertThat(buyerView.itemThumbnailUrl()).isEqualTo("/uploads/items/synthetic.png");
        assertThat(buyerView.peer().id()).isEqualTo(seller.id());
        as(seller); var sellerView=messages.history(id,null,null,30).conversation();
        assertThat(sellerView.buyer()).isFalse(); assertThat(sellerView.peer().id()).isEqualTo(buyer.id());
        jdbc.update("UPDATE `user` SET nickname='same-name' WHERE id IN (?,?)",buyer.id(),seller.id());
        assertThat(messages.history(id,null,null,30).conversation().peer().id()).isEqualTo(buyer.id());
    }
    @Test void concurrentCreateUsesOneConversation() throws Exception {
        Set<Long> ids=new HashSet<>(parallel(8,()->{as(buyer);return messages.create(itemId).id();}));
        assertThat(ids).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversation WHERE item_id=? AND buyer_id=?",Long.class,itemId,buyer.id())).isEqualTo(1);
    }
    @Test void trustedOrderNoticeIsPrivateIdempotentAndTransactional() throws Exception {
        var event=new OrderNotificationService.OrderNotice(itemId,buyer.id(),seller.id(),seller.id(),"event:"+UUID.randomUUID(),"合成订单通知");
        assertThatThrownBy(()->notifications.notifyOrderEvent(event)).isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        long id=transaction.execute(status->notifications.notifyOrderEvent(event));
        assertThat((Long) transaction.execute(status->notifications.notifyOrderEvent(event))).isEqualTo(id);
        as(seller); var received=messages.history(id,null,null,30).items();
        assertThat(received).hasSize(1); assertThat(received.get(0).msgType()).isEqualTo("system_notice"); assertThat(received.get(0).senderId()).isNull();
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
        as(buyer); assertThat(messages.history(id,null,null,30).items()).isEmpty(); assertThat(messages.list(null,30).totalUnread()).isZero();
        var rolled=new OrderNotificationService.OrderNotice(itemId,buyer.id(),seller.id(),buyer.id(),"event:"+UUID.randomUUID(),"回滚通知");
        transaction.execute(status->{ notifications.notifyOrderEvent(rolled); status.setRollbackOnly(); return null; });
        assertThat(messages.history(id,null,null,30).items()).isEmpty();
        mvc.perform(post("/api/v1/conversations/"+id+"/messages").with(authentication(token(buyer))).with(csrf()).contentType("application/json").content("{\"content\":\"test\",\"msgType\":\"system_notice\"}"))
            .andExpect(status().isBadRequest());
    }
    @Test void publicOrderNoticeMapsAllTwelveEventsValidatesAndNeedsNoSession() {
        SecurityContextHolder.clearContext();
        for (var event : OrderNoticeEventType.values()) {
            var command=new OrderNoticeCommand(1000+event.ordinal(),itemId,buyer.id(),seller.id(),seller.id(),event);
            long id=transaction.execute(status->orderNotices.sendOrderNotice(command));
            var stored=jdbc.queryForObject("SELECT content FROM message WHERE event_key=?",String.class,
                    "order:"+command.orderId()+":"+event.name()+":"+seller.id());
            assertThat(stored).isEqualTo(OrderNoticeService.content(event));
            assertThat(stored).isNotBlank();
            assertThat(id).isPositive();
        }
        var invalid=List.of(new OrderNoticeCommand(0,itemId,buyer.id(),seller.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED),
                new OrderNoticeCommand(1,itemId,buyer.id(),seller.id(),other.id(),OrderNoticeEventType.ORDER_CREATED),
                new OrderNoticeCommand(1,itemId,buyer.id(),buyer.id(),buyer.id(),OrderNoticeEventType.ORDER_CREATED));
        for (var command:invalid) assertThatThrownBy(()->transaction.execute(status->orderNotices.sendOrderNotice(command)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->orderNotices.sendOrderNotice(new OrderNoticeCommand(1,itemId,buyer.id(),seller.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED)))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }
    @Test void publicOrderNoticeDeduplicatesRecipientAndSeparatesBothRecipients() {
        long orderId=987654321L;
        var toBuyer=new OrderNoticeCommand(orderId,itemId,buyer.id(),seller.id(),buyer.id(),OrderNoticeEventType.ORDER_ACCEPTED);
        var toSeller=new OrderNoticeCommand(orderId,itemId,buyer.id(),seller.id(),seller.id(),OrderNoticeEventType.ORDER_ACCEPTED);
        long id=transaction.execute(status->orderNotices.sendOrderNotice(toBuyer));
        assertThat((Long)transaction.execute(status->orderNotices.sendOrderNotice(toBuyer))).isEqualTo(id);
        assertThat((Long)transaction.execute(status->orderNotices.sendOrderNotice(toSeller))).isEqualTo(id);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE conversation_id=? AND msg_type='system_notice'",Integer.class,id)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT event_key) FROM message WHERE conversation_id=? AND msg_type='system_notice'",Integer.class,id)).isEqualTo(2);
        as(buyer);
        var buyerMessages=messages.history(id,null,null,30).items();
        assertThat(buyerMessages).hasSize(1).allMatch(message->message.msgType().equals("system_notice"));
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
        as(seller);
        var sellerMessages=messages.history(id,null,null,30).items();
        assertThat(sellerMessages).hasSize(1).allMatch(message->message.msgType().equals("system_notice"));
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
    }
    @Test void publicOrderNoticeRollsBackWithCallerTransaction() {
        var command=new OrderNoticeCommand(773311L,itemId,buyer.id(),seller.id(),seller.id(),OrderNoticeEventType.ORDER_CREATED);
        transaction.execute(status->{ orderNotices.sendOrderNotice(command); status.setRollbackOnly(); return null; });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE event_key=?",Integer.class,
                "order:773311:ORDER_CREATED:"+seller.id())).isZero();
    }
    @Test void concurrentRepeatedNoticeUsesOneConversationAndOneEvent() throws Exception {
        var event=new OrderNotificationService.OrderNotice(itemId,buyer.id(),seller.id(),seller.id(),"event:"+UUID.randomUUID(),"并发通知");
        var ids=new HashSet<>(parallel(6,()->transaction.execute(status->notifications.notifyOrderEvent(event))));
        assertThat(ids).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM message WHERE event_key=?",Integer.class,event.eventKey())).isEqualTo(1);
        as(seller); assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
    }
    @Test void noticesReuseExistingAndIsolateBuyersEvenWhenReadOnly() {
        long first=conversation(); as(other); long second=messages.create(itemId).id();
        state("off_shelf");
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=?",seller.id());
        var event=new OrderNotificationService.OrderNotice(itemId,buyer.id(),seller.id(),buyer.id(),"event:"+UUID.randomUUID(),"只给买家的通知");
        assertThat((Long) transaction.execute(status->notifications.notifyOrderEvent(event))).isEqualTo(first);
        as(buyer); assertThat(messages.history(first,null,null,30).items()).hasSize(1);
        code(()->messages.send(first,"普通消息"),"CONVERSATION_READ_ONLY");
        as(other); assertThat(messages.history(second,null,null,30).items()).isEmpty();
        var conflict=new OrderNotificationService.OrderNotice(itemId,other.id(),seller.id(),other.id(),event.eventKey(),"不同内容");
        assertThatThrownBy(()->transaction.execute(status->notifications.notifyOrderEvent(conflict))).isInstanceOf(IllegalArgumentException.class);
        var invalid=new OrderNotificationService.OrderNotice(itemId,buyer.id(),other.id(),buyer.id(),"event:"+UUID.randomUUID(),"无效卖家");
        assertThatThrownBy(()->transaction.execute(status->notifications.notifyOrderEvent(invalid))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void textIsPersistedAndXssRemainsLiteral() {
        long id=conversation(); var message=messages.send(id,"<img src=x onerror=alert('x')>");
        assertThat(messages.history(id,null,null,30).items()).containsExactly(message);
        assertThat(jdbc.queryForObject("SELECT content FROM message WHERE id=?",String.class,message.id())).contains("onerror");
    }
    @Test void emptyAndLengthBoundaries() {
        long id=conversation(); code(()->messages.send(id," \n\t"),"INVALID_INPUT");
        code(()->messages.send(id,"\u200B"),"INVALID_INPUT"); code(()->messages.send(id,"\u0000"),"INVALID_INPUT");
        code(()->messages.send(id,"字".repeat(501)),"INVALID_INPUT");
        assertThat(messages.send(id,"😀".repeat(500)).content().codePointCount(0,1000)).isEqualTo(500);
    }
    @Test void contactBlockedWithoutPersistence() {
        long id=conversation();
        for(String text:List.of("电话：13800138000","１3８００１３８０００","1 3 8 0 0 1 3 8 0 0 0","微信 abc_123","QQ: 12345678","QQ号码是123456","wx: sample_id","12345678")) code(()->messages.send(id,text),"CONTACT_BLOCKED");
        assertThat(messages.history(id,null,null,30).items()).isEmpty();
    }
    @Test void v11BlockedMessageDoesNotIncreaseUnread() {
        long id=conversation();
        for(String text:List.of("微信 example.com","１ ３ ８ ０ ０ １ ３ ８ ０ ０ ０","傻 逼","代 考","裸 聊","刷 信 誉")) code(()->messages.send(id,text),"CONTACT_BLOCKED");
        assertThat(messages.history(id,null,null,30).items()).isEmpty();
        as(seller); assertThat(messages.list(null,30).totalUnread()).isZero();
    }
    @Test void ordinaryTradeNumbersAllowed() {
        long id=conversation();
        for(String text:List.of("价格 120.50 元，2 件，明天 18:30 图书馆见","iPhone 15 256GB","型号 123456，价格 10000 元","还价 88 元可以吗","10000")) messages.send(id,text);
        assertThat(messages.history(id,null,null,30).items()).hasSize(5);
    }
    @Test void outsiderCannotReadSendOrMarkRead() throws Exception {
        long id=conversation(); var message=messages.send(id,"你好"); as(other);
        code(()->messages.history(id,null,null,30),"FORBIDDEN"); code(()->messages.send(id,"越权"),"FORBIDDEN"); code(()->messages.read(id,message.id()),"FORBIDDEN");
        mvc.perform(get("/api/v1/conversations/"+id+"/messages").with(authentication(token(other)))).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void unreadReadCursorMonotonicAndScoped() {
        long id=conversation(); var first=messages.send(id,"第一条"); var second=messages.send(id,"第二条");
        assertThat(messages.list(null,30).totalUnread()).isZero(); as(seller);
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(2); messages.read(id,second.id()); messages.read(id,first.id());
        assertThat(messages.list(null,30).totalUnread()).isZero(); messages.send(id,"回复"); as(buyer);
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(1);
        code(()->messages.read(id,Long.MAX_VALUE),"INVALID_INPUT");
    }
    @Test void stablePaginationAndIncrementalPolling() {
        long id=conversation(); var ids=new ArrayList<Long>(); for(int i=0;i<7;i++) ids.add(messages.send(id,"消息 "+i).id());
        var recent=messages.history(id,null,null,3); assertThat(recent.items().stream().map(m->m.id())).containsExactlyElementsOf(ids.subList(4,7));
        var previous=messages.history(id,recent.nextBeforeId(),null,3); assertThat(previous.items().stream().map(m->m.id())).containsExactlyElementsOf(ids.subList(1,4));
        messages.send(id,"新增"); var poll=messages.history(id,null,ids.get(6),3); assertThat(poll.items()).hasSize(1); assertThat(poll.items().get(0).content()).isEqualTo("新增");
        code(()->messages.history(id,1L,2L,30),"INVALID_INPUT"); code(()->messages.history(id,null,null,51),"INVALID_INPUT");
    }
    @Test void soldKeepsEveryExistingBuyerWritable() {
        long first=conversation(); as(other); long second=messages.create(itemId).id(); state("sold");
        messages.send(second,"未成交买家继续沟通"); as(buyer); messages.send(first,"成交买家继续沟通");
        as(seller); messages.send(first,"卖家回复"); assertThat(messages.history(first,null,null,30).conversation().readOnly()).isFalse();
        Account fresh=account(); as(fresh); code(()->messages.create(itemId),"ITEM_NOT_OPEN");
    }
    @Test void offShelfRetainsHistoryAndRejectsWrites() {
        long id=conversation(); messages.send(id,"保留历史"); state("off_shelf");
        code(()->messages.send(id,"不得入库"),"CONVERSATION_READ_ONLY");
        assertThat(messages.history(id,null,null,30).items()).hasSize(1); assertThat(messages.history(id,null,null,30).conversation().readOnlyReason()).isEqualTo("ITEM_OFF_SHELF");
        assertThat(messages.create(itemId).id()).isEqualTo(id);
    }
    @Test void bannedPeerPreservesHistoryAndActorIsRejected() {
        long id=conversation(); messages.send(id,"历史");
        jdbc.update("UPDATE `user` SET role='admin' WHERE id=?",other.id()); as(other); statuses.setBanned(seller.id(),true); as(buyer);
        code(()->messages.send(id,"不能发"),"CONVERSATION_READ_ONLY"); assertThat(messages.history(id,null,null,30).items()).hasSize(1);
        as(seller); assertThatThrownBy(()->messages.list(null,30)).isInstanceOf(M01Exception.class);
    }
    @Test void unavailableItemKeepsHistoryButCannotCreateOrSend() {
        long id=conversation(); messages.send(id,"已存在"); items.data.remove(itemId);
        code(()->messages.create(ITEM_IDS.incrementAndGet()),"ITEM_NOT_FOUND"); code(()->messages.send(id,"失败"),"CONVERSATION_READ_ONLY");
        assertThat(messages.history(id,null,null,30).conversation().readOnlyReason()).isEqualTo("ITEM_UNAVAILABLE");
    }
    @Test void concurrentSendIsOrderedAndUnreadNotLost() throws Exception {
        long id=conversation(); parallel(12,()->{as(buyer); return messages.send(id,"并发消息").id();}); as(seller);
        var rows=messages.history(id,null,null,30).items(); assertThat(rows).hasSize(12); assertThat(rows.stream().map(m->m.id())).isSorted().doesNotHaveDuplicates();
        assertThat(messages.list(null,30).totalUnread()).isEqualTo(12);
    }
    @Test void httpContractIgnoresClientSenderAndHidesEmail() throws Exception {
        long id=conversation();
        mvc.perform(post("/api/v1/conversations/"+id+"/messages").with(authentication(token(buyer))).with(csrf()).contentType("application/json").content("{\"content\":\"你好\",\"senderId\":"+other.id()+"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.senderId").value(buyer.id()));
        var response=mvc.perform(get("/api/v1/conversations").with(authentication(token(buyer)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("@mail.","email","code_digest");
        assertThat(json.readTree(response).path("data").path("items").get(0).path("peer").has("role")).isFalse();
    }
    <T> List<T> parallel(int count,Callable<T> operation) throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(count);
        try {
            var ready=new CountDownLatch(count);var start=new CountDownLatch(1);var tasks=new ArrayList<Future<T>>();
            for(int i=0;i<count;i++) tasks.add(pool.submit(()->{ready.countDown();start.await();try{return operation.call();}finally{SecurityContextHolder.clearContext();}}));
            assertThat(ready.await(5,TimeUnit.SECONDS)).isTrue();start.countDown();var results=new ArrayList<T>();for(var task:tasks) results.add(task.get(25,TimeUnit.SECONDS));return results;
        } finally {pool.shutdownNow();}
    }
}
