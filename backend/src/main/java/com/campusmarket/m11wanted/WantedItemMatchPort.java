package com.campusmarket.m11wanted;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** M11 求购撮合读取在售商品的跨模块端口（只读，不直接访问 item 表）。 */
public interface WantedItemMatchPort {

    record ItemMatch(
            Long id,
            Long sellerId,
            Long categoryId,
            String title,
            String description,
            BigDecimal price,
            Integer condition,
            LocalDateTime createdAt,
            String coverUrl) {
    }

    /** 返回一批在售商品候选，按最新发布优先；服务层再做分类/关键词评分与拉黑过滤。 */
    List<ItemMatch> findOnSaleItems(int limit);
}