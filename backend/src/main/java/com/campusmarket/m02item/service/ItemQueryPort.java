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

    /**
     * 商品当前状态（on_sale / sold / off_shelf），不存在返回 null。
     * 供 M04 下单前校验在售、M05 已售商品禁止未沟通用户发起新会话使用。
     */
    String findStatus(Long itemId);

    /** 批量取商品卡片（含封面），用于收藏列表等聚合场景；不存在的 ID 直接忽略。 */
    Map<Long, ItemCardVO> findCardsByIds(Collection<Long> itemIds);
}
