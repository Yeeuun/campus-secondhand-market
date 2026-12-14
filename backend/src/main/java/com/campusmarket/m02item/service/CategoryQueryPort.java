package com.campusmarket.m02item.service;

/**
 * E（M08 分类维护）提供给 B 的只读分类契约。
 * M02/M03 不直接读写 category 表；未提供实现时跳过分类校验，详情页 categoryName 为空。
 */
public interface CategoryQueryPort {

    boolean exists(Long categoryId);

    String findName(Long categoryId);
}
