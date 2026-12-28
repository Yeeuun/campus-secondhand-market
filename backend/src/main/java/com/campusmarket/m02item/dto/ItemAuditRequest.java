package com.campusmarket.m02item.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 商品审核入参，由 M08（E）在 /admin/items/audit 中组装后调用 B 的 Service。
 * approved 只改审核态；rejected 等价于强制下架并记录原因。
 */
public record ItemAuditRequest(
        @NotBlank(message = "result 不能为空")
        @Pattern(regexp = "approved|rejected", message = "result 仅支持 approved 或 rejected")
        String result,

        @Size(max = 200, message = "处置原因不得超过 200 字")
        String reason) {
}
