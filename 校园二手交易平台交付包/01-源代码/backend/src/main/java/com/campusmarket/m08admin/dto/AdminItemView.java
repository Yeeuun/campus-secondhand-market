package com.campusmarket.m08admin.dto;

import java.math.BigDecimal;

public record AdminItemView(long id, String title, long categoryId, String seller,
                            BigDecimal price, String status, String auditStatus,
                            String createdAt, String detail, String coverUrl) {}
