package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemSaveRequest;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 商品送审文本脱敏与编辑版本标识（sourceKey）规则。 */
class ItemAuditTextTest {

    @Test
    @DisplayName("送审文本保留标题与描述，剔除邮箱、手机号、站外联系方式与凭证")
    void auditTextKeepsContentButRedactsPrivateData() {
        String text = ItemAuditRedactor.itemText("九成新 高数教材",
                "几乎全新，加微信 abc12345，邮箱 a.b@mail.szpu.edu.cn，电话 13812345678，密码：secret123");

        assertTrue(text.contains("九成新 高数教材"));
        assertTrue(text.contains("几乎全新"));
        assertFalse(text.contains("abc12345"));
        assertFalse(text.contains("a.b@mail.szpu.edu.cn"));
        assertFalse(text.contains("13812345678"));
        assertFalse(text.contains("secret123"));
        assertTrue(text.contains("[联系方式已脱敏]"));
        assertTrue(text.contains("[邮箱已脱敏]"));
        assertTrue(text.contains("[电话已脱敏]"));
    }

    @Test
    @DisplayName("超长描述被截断到 1200 字以内，空字段不报错")
    void auditTextIsBoundedAndNullSafe() {
        String longDescription = "好".repeat(3000);

        assertEquals(1200, ItemAuditRedactor.itemText("标题", longDescription).length());
        assertEquals("", ItemAuditRedactor.itemText(null, null));
    }

    @Test
    @DisplayName("编辑版本标识：同一内容重试稳定，新内容变化，长度不超过 80")
    void updateSourceKeyIsStableAndBounded() {
        ItemSaveRequest request = request("九成新 高数教材", "几乎全新", List.of("/uploads/202612/book.jpg"));
        ItemSaveRequest sameContent = request(" 九成新 高数教材 ", "几乎全新", List.of("/uploads/202612/book.jpg"));
        ItemSaveRequest changed = request("九成新 高数教材", "降价出，几乎全新", List.of("/uploads/202612/book.jpg"));

        String key = ItemService.updateSourceKey(42L, request);

        assertEquals(key, ItemService.updateSourceKey(42L, sameContent));
        assertNotEquals(key, ItemService.updateSourceKey(42L, changed));
        assertTrue(key.startsWith("item-update-42-"), key);
        assertTrue(key.length() <= 80, key);
    }

    private static ItemSaveRequest request(String title, String description, List<String> images) {
        return new ItemSaveRequest(title, 1L, new BigDecimal("25.00"), 2, description, images);
    }
}