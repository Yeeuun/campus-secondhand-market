package com.campusmarket.m05message;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m13block.service.BlockService;
import com.campusmarket.m05message.service.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:m13;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql,classpath:m05-test-schema.sql","m05.dev-items-enabled=false"})
@ActiveProfiles("test") @AutoConfigureMockMvc @Import(MessageAcceptance.Support.class)
class M13BlockIntegrationTest {
    @Autowired BlockService blocks;
    @Autowired MessageService messages;
    @Autowired AccountRepository accounts;
    @Autowired MessageAcceptance.FakeItems items;
    @Autowired MockMvc mvc;
    Account a,b,c; long item;
    void as(Account account) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(account.id()),null,List.of())); }
    @BeforeEach void setup() {
        a=accounts.create("m13-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now());
        b=accounts.create("m13-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now());
        c=accounts.create("m13-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now());
        item=MessageAcceptance.ITEM_IDS.incrementAndGet();
        items.data.put(item,new ItemMessagingQuery.Item(item,b.id(),"测试教材","on_sale")); as(a);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    void denied(Runnable operation) { assertThatThrownBy(operation::run).isInstanceOfSatisfying(M05Exception.class,e->assertThat(e.code()).isEqualTo("USER_BLOCKED")); }
    @Test void tcP21301BlockListIdempotencyAndValidation() {
        blocks.block(b.id()); blocks.block(b.id());
        assertThat(blocks.myBlocks()).extracting(x->x.id()).containsExactly(b.id());
        assertThat(blocks.activelyBlocked(a.id(),List.of(b.id(),c.id()))).containsExactly(b.id());
        assertThat(blocks.blockedRelations(b.id(),List.of(a.id(),c.id()))).containsExactly(a.id());
        assertThatThrownBy(()->blocks.block(a.id())).hasMessageContaining("自己");
        assertThatThrownBy(()->blocks.block(Long.MAX_VALUE)).hasMessageContaining("用户不存在");
        as(c); blocks.unblock(b.id()); assertThat(blocks.myBlocks()).isEmpty();
        as(a); assertThat(blocks.hasBlocked(a.id(),b.id())).isTrue();
        blocks.unblock(b.id()); blocks.unblock(b.id()); assertThat(blocks.myBlocks()).isEmpty();
    }
    @Test void tcP21302BothDirectionsAndHistoricalMessages() {
        long thread=messages.create(item).id(); messages.send(thread,"历史消息");
        blocks.block(b.id()); denied(()->messages.send(thread,"blocked")); denied(()->messages.create(item));
        as(c); assertThat(messages.create(item).id()).isPositive();
        as(b); denied(()->messages.send(thread,"blocked"));
        blocks.block(a.id()); blocks.unblock(a.id()); denied(()->messages.send(thread,"still blocked"));
        as(a); assertThat(messages.history(thread,null,null,30).items()).hasSize(1);
        blocks.unblock(b.id()); assertThat(messages.send(thread,"restored").content()).isEqualTo("restored");
    }
    @Test void tcP21303RestSessionCsrfAndPublicProjection() throws Exception {
        var auth=new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(a.id()),null,List.of());
        mvc.perform(post("/api/v1/blocks").with(authentication(auth)).contentType("application/json").content("{\"blockedId\":"+b.id()+"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/blocks").with(authentication(auth)).with(csrf()).contentType("application/json")
                .content("{\"blockedId\":"+b.id()+",\"blockerId\":"+c.id()+"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/blocks").with(authentication(auth))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(b.id()))
                .andExpect(jsonPath("$.data[0].email").doesNotExist());
        mvc.perform(delete("/api/v1/blocks/"+b.id()).with(authentication(auth)).with(csrf())).andExpect(status().isOk());
        assertThat(blocks.hasBlocked(a.id(),b.id())).isFalse();
    }
    @Test void tcP21304ConcurrentBlockAndSendSerializeOnUserRows() throws Exception {
        long thread=messages.create(item).id();
        ExecutorService pool=Executors.newFixedThreadPool(2);
        CountDownLatch start=new CountDownLatch(1);
        try {
            Future<?> blocking=pool.submit(()->{ as(a); try { start.await(); blocks.block(b.id()); } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); } finally { SecurityContextHolder.clearContext(); } });
            Future<?> sending=pool.submit(()->{ as(b); try { start.await(); try { messages.send(thread,"并发消息"); } catch(M05Exception e) { if(!"USER_BLOCKED".equals(e.code())) throw e; } } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); } finally { SecurityContextHolder.clearContext(); } });
            start.countDown(); blocking.get(10,TimeUnit.SECONDS); sending.get(10,TimeUnit.SECONDS);
            as(a); denied(()->messages.send(thread,"后续消息"));
        } finally { pool.shutdown(); }
    }
}
