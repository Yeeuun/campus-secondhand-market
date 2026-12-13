package com.campusmarket.common;


public record Page<T>(java.util.List<T> items, long total) {}
