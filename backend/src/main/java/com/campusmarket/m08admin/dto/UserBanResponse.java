package com.campusmarket.m08admin.dto;

public record UserBanResponse(long userId, String status, int cancelledOrders, int offShelfItems,
                              String message) {}
