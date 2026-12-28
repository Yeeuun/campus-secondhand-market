package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemDetailVO;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * V2.10 分类联动：接入 M08 分类端口后，商品详情按 category_id 显示分类名；
 * 端口缺失或查询异常时降级为未分类，不影响详情展示。
 */
class ItemServiceCategoryNameTest {

    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemImageRepository images = mock(ItemImageRepository.class);
    private final Environment environment = mock(Environment.class);

    @BeforeEach
    void prepare() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(images.findUrlsByItemId(anyLong())).thenReturn(List.of("/uploads/cover.png"));
        when(items.findById(5L)).thenReturn(onSale());
    }

    @Test
    @DisplayName("详情按分类端口返回分类名，不再显示“未分类”")
    void detailShowsCategoryName() {
        CategoryQueryPort categories = mock(CategoryQueryPort.class);
        when(categories.findName(12L)).thenReturn("教材书籍");

        ItemDetailVO detail = service(provider(categories)).detail(5L, 9L, false);

        assertEquals(12L, detail.getCategoryId());
        assertEquals("教材书籍", detail.getCategoryName());
    }

    @Test
    @DisplayName("分类端口缺失或查询异常时 categoryName 为空，详情仍正常返回")
    void detailDegradesWhenCategoryUnavailable() {
        assertNull(service(provider(null)).detail(5L, 9L, false).getCategoryName());

        CategoryQueryPort broken = mock(CategoryQueryPort.class);
        when(broken.findName(anyLong())).thenThrow(new IllegalStateException("m08 down"));
        assertNull(service(provider(broken)).detail(5L, 9L, false).getCategoryName());
    }

    private ItemService service(ObjectProvider<CategoryQueryPort> categories) {
        return new ItemService(items, images, categories,
                provider(null), provider(null), provider(null), provider(null), provider(null),
                provider(null), provider(null), provider(null), provider(null), provider(null),
                provider(null), mock(SubscriptionMatchPort.class),
                mock(SubscriptionNotificationPort.class), provider(null), environment);
    }

    private static Item onSale() {
        return new Item(5L, 7L, 12L, "高数下册教材", new BigDecimal("25.00"), 2, "九成新",
                ItemStatus.ON_SALE, ItemStatus.AUDIT_APPROVED, null, null, null, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}