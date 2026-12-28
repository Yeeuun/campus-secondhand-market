package com.campusmarket.m02item.dto;

import java.util.List;

/** 分页返回结构，与前端约定的 items / total / page / pageSize 一致。 */
public record PageResult<T>(List<T> items, long total, int page, int pageSize) {

    public static <T> PageResult<T> of(List<T> items, long total, int page, int pageSize) {
        return new PageResult<>(items, total, page, pageSize);
    }
}
