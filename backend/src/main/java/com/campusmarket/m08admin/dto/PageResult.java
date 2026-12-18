package com.campusmarket.m08admin.dto;

import java.util.List;

public record PageResult<T>(List<T> items, int page, int size, long total) {
}
