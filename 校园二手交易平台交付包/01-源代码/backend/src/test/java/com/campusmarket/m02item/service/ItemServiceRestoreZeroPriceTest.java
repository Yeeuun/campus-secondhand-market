package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemStatus;
import com.campusmarket.m02item.entity.Item;
import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * BUG-B01 回归：零元商品取消订单后必须恢复在售（FR-P1-02-05、BR-P1-04-02）。
 * 只有价格缺失或为负（数据异常）时才保持不可恢复，并按下架来源 seller 留痕。
 */
class ItemServiceRestoreZeroPriceTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final AccountStatusPort accounts = mock(AccountStatusPort.class);
    private final Environment environment = mock(Environment.class);
    private ItemService service;

    @BeforeEach
    void prepare() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(images.findUrlsByItemId(anyLong())).thenReturn(List.of("/uploads/cover.png"));
        when(accounts.isActive(7L)).thenReturn(true);
        service = new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(accounts), provider(null), provider(null), provider(null),
                mock(SubscriptionMatchPort.class), mock(SubscriptionNotificationPort.class), provider(null), environment);
    }

    @Test
    @DisplayName("零元商品取消订单后恢复在售")
    void zeroPriceItemRestoresOnSale() {
        when(items.findById(9L)).thenReturn(soldItem(9L, "0.00"));
        when(items.updateStatusOnly(9L, ItemStatus.ON_SALE)).thenReturn(1);

        assertEquals(ItemTradePort.RestoreOutcome.RESTORED_ON_SALE, service.restoreOnSaleIfSold(9L));

        verify(items).updateStatusOnly(9L, ItemStatus.ON_SALE);
        verify(items, never()).updateStatus(anyLong(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("正常价格商品取消订单后恢复在售（对照组）")
    void normalPriceItemRestoresOnSale() {
        when(items.findById(10L)).thenReturn(soldItem(10L, "25.00"));
        when(items.updateStatusOnly(10L, ItemStatus.ON_SALE)).thenReturn(1);

        assertEquals(ItemTradePort.RestoreOutcome.RESTORED_ON_SALE, service.restoreOnSaleIfSold(10L));
    }

    @Test
    @DisplayName("负价视为数据异常，转 seller 来源下架且不恢复在售")
    void negativePriceItemStaysUnavailable() {
        when(items.findById(11L)).thenReturn(soldItem(11L, "-0.01"));

        assertEquals(ItemTradePort.RestoreOutcome.KEPT_UNAVAILABLE, service.restoreOnSaleIfSold(11L));

        verify(items).updateStatus(11L, ItemStatus.OFF_SHELF, ItemStatus.SOURCE_SELLER,
                "商品信息不完整，请补充后重新上架", ItemStatus.AUDIT_PENDING);
        verify(items, never()).updateStatusOnly(anyLong(), anyString());
    }

    private static Item soldItem(long id, String price) {
        return new Item(id, 7L, 1L, "二手教材", new BigDecimal(price), 2, "九成新",
                ItemStatus.SOLD, ItemStatus.AUDIT_PENDING, null, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}