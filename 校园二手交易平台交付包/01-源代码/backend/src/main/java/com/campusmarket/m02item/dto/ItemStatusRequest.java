package com.campusmarket.m02item.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 卖家上下架动作，action 仅支持 off_shelf / on_shelf。 */
public record ItemStatusRequest(
        @NotBlank(message = "action 不能为空")
        @Pattern(regexp = "off_shelf|on_shelf", message = "action 仅支持 off_shelf 或 on_shelf")
        String action) {
}
