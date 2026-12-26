package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.NotBlank;

public record OrderCancelRequest(@NotBlank String reason) {}
