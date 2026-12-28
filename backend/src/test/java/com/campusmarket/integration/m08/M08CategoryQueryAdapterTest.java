package com.campusmarket.integration.m08;

import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.service.CategoryService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** M08 分类契约实现：可用性口径、名称解析与分类未初始化时的放行。 */
class M08CategoryQueryAdapterTest {

    private static Category category(long id, Long parentId, String name, boolean enabled) {
        return new Category(id, parentId, name, parentId == null ? 1 : 2, 0, enabled,
                LocalDateTime.now(), LocalDateTime.now());
    }

    private static M08CategoryQueryAdapter adapter(List<Category> categories) {
        CategoryService service = mock(CategoryService.class);
        when(service.listCategories()).thenReturn(categories);
        return new M08CategoryQueryAdapter(service);
    }

    @Test
    @DisplayName("启用的一级分类与启用父类下的子分类可用；停用分类与停用父类下的子分类不可用")
    void availabilityFollowsEnabledChain() {
        M08CategoryQueryAdapter adapter = adapter(List.of(
                category(1L, null, "教材书籍", true),
                category(2L, 1L, "高数", true),
                category(3L, null, "闲置数码", false),
                category(4L, 3L, "耳机", true)));

        assertTrue(adapter.exists(1L));
        assertTrue(adapter.exists(2L));
        assertFalse(adapter.exists(3L));
        assertFalse(adapter.exists(4L));
        assertFalse(adapter.exists(99L));
        assertFalse(adapter.exists(null));
    }

    @Test
    @DisplayName("分类未初始化或查询异常时放行，避免阻断全站发布")
    void failOpenWhenCategoryServiceUnavailable() {
        assertTrue(adapter(List.of()).exists(42L));

        CategoryService broken = mock(CategoryService.class);
        when(broken.listCategories()).thenThrow(new IllegalStateException("db down"));
        M08CategoryQueryAdapter degraded = new M08CategoryQueryAdapter(broken);
        // 放行仅针对“查不到分类数据”：校验跳过，名称降级为空（前端显示未分类）
        assertTrue(degraded.exists(42L));
        assertNull(degraded.findName(42L));
    }

    @Test
    @DisplayName("按 ID 返回分类名，未找到返回 null")
    void resolvesCategoryName() {
        M08CategoryQueryAdapter adapter = adapter(List.of(
                category(1L, null, "教材书籍", true),
                category(2L, 1L, "高数", true)));

        assertEquals("教材书籍", adapter.findName(1L));
        assertEquals("高数", adapter.findName(2L));
        assertNull(adapter.findName(99L));
        assertNull(adapter.findName(null));
    }
}