package com.campusmarket.m02item.service;

import com.campusmarket.m02item.dto.ItemCardVO;

import java.util.Collection;
import java.util.Map;

/**
 * M02 提供给 M03（检索与收藏）与其他模块的商品查询契约。
 * 只返回 M02 拥有的数据，不暴露其他模块的表。
 */
public interface ItemQueryPort {

    /** 商品是否存在。 */
    boolean exists(Long itemId);

    /** 批量取商品卡片（含封面），用于收藏列表等聚合场景；不存在的 ID 直接忽略。 */
    Map<Long, ItemCardVO> findCardsByIds(Collection<Long> itemIds);
}
