package com.campusmarket.m04order.service;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m04order.repository.TradeOrderRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderCreateAccountBarrierTest {
    @Test void adapterSortsDeduplicatesAndRejectsInactiveOrIncompleteFacts() {
        var current=mock(CurrentUserService.class);
        var directory=mock(UserDirectoryService.class);
        var adapter=new M01OrderIdentityAdapter(current,directory);
        var active1=new UserDirectoryService.User(1,"",null,"active","user");
        var active2=new UserDirectoryService.User(2,"",null,"active","user");
        when(directory.lockAll(anyCollection())).thenReturn(List.of(active1,active2));
        adapter.lockAndRequireActiveAccounts(List.of(2L,1L,2L));
        verify(directory).lockAll(argThat(ids -> List.copyOf(ids).equals(List.of(1L,2L))));
        when(directory.lockAll(anyCollection())).thenReturn(List.of(active1,new UserDirectoryService.User(2,"",null,"banned","user")));
        assertEquals("ACCOUNT_BANNED",assertThrows(M01Exception.class,()->adapter.lockAndRequireActiveAccounts(List.of(1L,2L))).code());
        when(directory.lockAll(anyCollection())).thenReturn(List.of(new UserDirectoryService.User(1,"",null,"banned","user"),active2));
        assertEquals("ACCOUNT_BANNED",assertThrows(M01Exception.class,()->adapter.lockAndRequireActiveAccounts(List.of(1L,2L))).code());
        when(directory.lockAll(anyCollection())).thenReturn(List.of(active1));
        assertEquals("DEPENDENCY_UNAVAILABLE",assertThrows(M01Exception.class,()->adapter.lockAndRequireActiveAccounts(List.of(1L,2L))).code());
        var missing=new M01Exception(404,"USER_NOT_FOUND","missing");
        when(directory.lockAll(anyCollection())).thenThrow(missing);
        assertSame(missing,assertThrows(M01Exception.class,()->adapter.lockAndRequireActiveAccounts(List.of(1L,2L))));
        var failure=new IllegalStateException("database failure");
        doThrow(failure).when(directory).lockAll(anyCollection());
        assertSame(failure,assertThrows(IllegalStateException.class,()->adapter.lockAndRequireActiveAccounts(List.of(1L,2L))));
    }

    @Test void creationLocksItemAndPendingOrdersBeforeAccountsAndWrites() {
        var identity=mock(OrderIdentityPort.class); var items=mock(OrderItemPort.class);
        var orders=mock(TradeOrderRepository.class); var notices=mock(OrderNoticePort.class);
        var conversations=mock(OrderConversationPort.class);
        when(identity.currentUserId()).thenReturn(2L);
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(conversations.hasConversation(10,2,3)).thenReturn(true);
        when(orders.insert(any())).thenReturn(9L);
        var service=new OrderApplicationService(identity,items,orders,mock(OrderLockingService.class),notices,conversations, org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        var request=new CreateOrderRequest(10L,LocalDateTime.now().plusDays(1),"library");
        assertEquals(9L,service.create(request).orderId());
        var calls=inOrder(items,orders,identity,conversations,notices);
        calls.verify(identity).currentUserId(); calls.verify(items).lockById(10);
        calls.verify(orders).hasPendingForUpdate(10,2);
        calls.verify(identity).lockAndRequireActiveAccounts(List.of(2L,3L));
        calls.verify(conversations).hasConversation(10,2,3); calls.verify(orders).insert(any());
        calls.verify(notices).sendOrderNotice(any());
        reset(orders,notices,conversations);
        doThrow(new M01Exception(403,"ACCOUNT_BANNED","banned")).when(identity).lockAndRequireActiveAccounts(anyCollection());
        assertThrows(M01Exception.class,()->service.create(request));
        verify(orders,never()).insert(any()); verifyNoInteractions(notices,conversations);
    }

    @Test void existingCreationGuardsStillPreventWrites() {
        var identity=mock(OrderIdentityPort.class); var items=mock(OrderItemPort.class);
        var orders=mock(TradeOrderRepository.class); var notices=mock(OrderNoticePort.class);
        var conversations=mock(OrderConversationPort.class);
        when(identity.currentUserId()).thenReturn(2L);
        var service=new OrderApplicationService(identity,items,orders,mock(OrderLockingService.class),notices,conversations, org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        var request=new CreateOrderRequest(10L,LocalDateTime.now().plusDays(1),"library");
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,2,"on_sale","book",BigDecimal.ONE,"/cover"));
        assertThrows(OrderApplicationService.SelfPurchaseException.class,()->service.create(request));
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"sold","book",BigDecimal.ONE,"/cover"));
        assertThrows(OrderApplicationService.OrderConflictException.class,()->service.create(request));
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(orders.hasPendingForUpdate(10,2)).thenReturn(true,false);
        assertThrows(OrderApplicationService.DuplicatePendingException.class,()->service.create(request));
        assertThrows(OrderApplicationService.ConversationRequiredException.class,()->service.create(request));
        verify(orders,never()).insert(any()); verifyNoInteractions(notices);
    }

    @Test void noticeFailureRollsBackActualOrderInsert() {
        var ds=new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:"+java.util.UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
        var jdbc=new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE trade_order (id BIGINT AUTO_INCREMENT PRIMARY KEY,item_id BIGINT,item_title_snapshot VARCHAR(40),item_price_snapshot DECIMAL(10,2),item_cover_snapshot VARCHAR(255),buyer_id BIGINT,seller_id BIGINT,status VARCHAR(20),appoint_time TIMESTAMP,appoint_place VARCHAR(100),agreed_at TIMESTAMP,buyer_confirmed_at TIMESTAMP,seller_confirmed_at TIMESTAMP,completed_at TIMESTAMP,cancel_by VARCHAR(16),cancel_reason VARCHAR(200),cancelled_at TIMESTAMP)");
        var identity=mock(OrderIdentityPort.class); var items=mock(OrderItemPort.class);
        var notices=mock(OrderNoticePort.class); var conversations=mock(OrderConversationPort.class);
        when(identity.currentUserId()).thenReturn(2L);
        when(items.lockById(10)).thenReturn(new OrderItemPort.LockedItem(10,3,"on_sale","book",BigDecimal.ONE,"/cover"));
        when(conversations.hasConversation(10,2,3)).thenReturn(true);
        when(notices.sendOrderNotice(any())).thenThrow(new IllegalStateException("notice failed"));
        var service=new OrderApplicationService(identity,items,new TradeOrderRepository(jdbc),mock(OrderLockingService.class),notices,conversations, org.mockito.Mockito.mock(com.campusmarket.m04order.service.OrderBlockPort.class));
        var tx=new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds));
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(s -> service.create(new CreateOrderRequest(10L,LocalDateTime.now().plusDays(1),"library"))));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM trade_order",Integer.class));
    }
}
