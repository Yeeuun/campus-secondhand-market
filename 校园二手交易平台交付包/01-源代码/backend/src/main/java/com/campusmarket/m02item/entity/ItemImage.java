package com.campusmarket.m02item.entity;

/** item_image 表实体（M02 数据所有权）。 */
public record ItemImage(Long id, Long itemId, String url, Integer sortNo, Integer isCover) {
}
