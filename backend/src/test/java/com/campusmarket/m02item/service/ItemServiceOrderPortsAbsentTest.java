package com.campusmarket.m02item.service;

import com.campusmarket.m02item.support.BizException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * M04 订单模块缺席（默认 m04.order.enabled=false）时 B 的降级行为：
 * 已售商品对非关联买家按不可见处理，不抛系统异常；降级同时打一次 WARN 便于发现开关没开。
 */
class ItemServiceOrderPortsAbsentTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final Environment environment = mock(Environment.class);

    @BeforeEach
    void prepare() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(images.findUrlsByItemId(anyLong())).thenReturn(List.of("/uploads/cover.png"));
        when(items.findById(5L)).thenReturn(sold());
    }

    @Test
    @DisplayName("订单端口缺席时已售商品对非关联买家不可见，且连续访问都保持稳定降级")
    void soldItemInvisibleWhenOrderPortAbsent() {
        ItemService service = service();

        for (int i = 0; i < 3; i++) {
            BizException denied = assertThrows(BizException.class, () -> service.detail(5L, 9L, false));
            assertEquals("该商品已下架或售出，仅卖家、关联订单用户与沟通过的买家可查看", denied.getMessage());
        }
    }

    @Test
    @DisplayName("订单端口缺席时卖家本人与管理员仍能查看已售商品")
    void sellerAndAdminStillSeeSoldItem() {
        ItemService service = service();

        assertEquals(5L, service.detail(5L, 7L, false).getId());
        assertEquals(5L, service.detail(5L, 9L, true).getId());
    }

    private ItemService service() {
        return new ItemService(items, images,
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null),
                mock(SubscriptionMatchPort.class), mock(SubscriptionNotificationPort.class), provider(null), environment);
    }

    private static Item sold() {
        return new Item(5L, 7L, 12L, "高数下册教材", new BigDecimal("25.00"), 2, "九成新",
                ItemStatus.SOLD, ItemStatus.AUDIT_APPROVED, null, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}