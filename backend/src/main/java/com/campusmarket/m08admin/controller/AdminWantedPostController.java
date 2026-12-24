package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.service.AdminWantedPostService;
import com.campusmarket.m11wanted.WantedPostModerationService.Post;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m08admin.service.AdminApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/wanted-posts")
public class AdminWantedPostController {
    private final AdminWantedPostService posts;

    public AdminWantedPostController(AdminWantedPostService posts) {
        this.posts = posts;
    }

    @GetMapping
    public ApiResponse<Page<Post>> list(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "") String keyword) {
        if (page < 1 || size < 1 || size > 100 || !java.util.Set.of("all", "open", "closed", "off_shelf").contains(status)
                || keyword.length() > 100 || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "求购筛选参数无效");
        }
        return ApiResponse.ok(posts.list(status, keyword.strip(), size, (page - 1) * size));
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
