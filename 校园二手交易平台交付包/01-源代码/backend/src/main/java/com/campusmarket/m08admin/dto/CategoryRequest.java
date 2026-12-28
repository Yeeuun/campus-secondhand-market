package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        Long parentId,
        @NotBlank @Size(max = 40) String name,
        @Min(0) @Max(9999) int sortOrder,
        @NotNull Boolean enabled,
        @NotBlank @Size(max = 200) String reason) {
}
