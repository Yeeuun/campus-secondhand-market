package com.campusmarket.m08admin.service;

import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m11wanted.WantedPostModerationService;
import com.campusmarket.m11wanted.WantedPostModerationService.Post;
import com.campusmarket.integration.abcd.support.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminWantedPostService {
    private final WantedPostModerationService posts;
    private final AdminActorResolver actors;
    private final AuditLogRepository audit;

    public AdminWantedPostService(WantedPostModerationService posts, AdminActorResolver actors, AuditLogRepository audit) {
        this.posts = posts;
        this.actors = actors;
        this.audit = audit;
    }

    public Post find(long id) {
        actors.requireAdminId();
        return requirePost(id);
    }

    public Page<Post> list(String status, String keyword, int size, int offset) {
        actors.requireAdminId();
        return posts.listForModeration(status, keyword, size, offset);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Post forceClose(long id, String reason) {
        long actor = actors.requireAdminId();
        String normalized = AdminDashboardService.normalizeReason(reason);
        if (id < 1) throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "求购 ID 无效");
        if (posts.forceClose(id)) audit.append(actor, "wanted_post", id, "WANTED_POST_FORCE_CLOSED", normalized);
        return requirePost(id);
    }

    private Post requirePost(long id) {
        return posts.find(id).orElseThrow(() -> new AdminApiException(HttpStatus.NOT_FOUND,
                "WANTED_POST_NOT_FOUND", "求购帖不存在"));
    }
}
