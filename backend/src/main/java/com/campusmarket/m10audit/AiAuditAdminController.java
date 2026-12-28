package com.campusmarket.m10audit;

import com.campusmarket.common.ApiResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/ai-audits")
public class AiAuditAdminController {
    private final AiAuditAdminService service;

    AiAuditAdminController(AiAuditAdminService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<AiAuditRecord>> list() {
        return ApiResponse.ok(service.list());
    }

    @GetMapping("/{targetType}/{targetId}")
    public ApiResponse<List<AiAuditRecord>> history(@PathVariable String targetType, @PathVariable long targetId) {
        return ApiResponse.ok(service.history(targetType, targetId));
    }

    @PostMapping("/{id}/review")
    public ApiResponse<Void> review(@PathVariable long id, @RequestBody ReviewRequest request) {
        service.reviewConversation(id, request.decision(), request.reason());
        return ApiResponse.ok(null);
    }

    public record ReviewRequest(String decision, String reason) {}
}
