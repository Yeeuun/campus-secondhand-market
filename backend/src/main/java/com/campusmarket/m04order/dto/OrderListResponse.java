package com.campusmarket.m04order.dto;

import java.util.List;

public record OrderListResponse(List<OrderSummary> items, long total) {}
