package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.NotBlank;

public record AdminReportDecisionRequest(@NotBlank String decision, @NotBlank String action,
                                         @NotBlank String reason) {}
