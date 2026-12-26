package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.NotBlank;

public record AdminItemReviewRequest(@NotBlank String decision, String reason) {}
