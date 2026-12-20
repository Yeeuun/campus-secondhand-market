package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.service.AdminWantedPostService;
import com.campusmarket.m11wanted.WantedPostModerationService.Post;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/wanted-posts")
public class AdminWantedPostController {
    private final AdminWantedPostService posts;

    public AdminWantedPostController(AdminWantedPostService posts) {
        this.posts = posts;
    }

    @GetMapping("/{id}")
    public ApiResponse<Post> find(@PathVariable long id) {
        return ApiResponse.ok(posts.find(id));
    }

    @PutMapping("/{id}/force-close")
    public ApiResponse<Post> forceClose(@PathVariable long id, @RequestBody CloseRequest request) {
        return ApiResponse.ok(posts.forceClose(id, request.reason()));
    }

    public record CloseRequest(String reason) {}
}
