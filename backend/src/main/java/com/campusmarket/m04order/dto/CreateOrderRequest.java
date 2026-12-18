package com.campusmarket.m04order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record CreateOrderRequest(@NotNull @Positive Long itemId,
                                 @NotNull LocalDateTime appointTime,
                                 @NotBlank @Size(max = 100) String appointPlace) {}
