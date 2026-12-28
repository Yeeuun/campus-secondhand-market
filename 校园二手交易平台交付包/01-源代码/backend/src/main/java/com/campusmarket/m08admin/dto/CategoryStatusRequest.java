package com.campusmarket.m08admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CategoryStatusRequest(
        @NotNull Boolean enabled,
        @NotBlank @Size(max = 200) String reason) {
}
