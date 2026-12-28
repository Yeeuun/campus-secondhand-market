package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.NotBlank;

public record UserBanRequest(@NotBlank String reason) {}
