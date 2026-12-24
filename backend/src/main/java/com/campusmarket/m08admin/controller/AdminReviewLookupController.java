package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m06review.service.ReviewModerationService;
import com.campusmarket.m08admin.service.AdminActorResolver;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reviews")
public class AdminReviewLookupController {
    private final ReviewModerationService reviews;
    private final AdminActorResolver actors;

    public AdminReviewLookupController(ReviewModerationService reviews, AdminActorResolver actors) {
        this.reviews = reviews;
        this.actors = actors;
    }

    @GetMapping("/{id}")
    public ApiResponse<ReviewPreview> find(@PathVariable long id) {
        actors.requireAdminId();
        var review = reviews.require(id);
        return ApiResponse.ok(new ReviewPreview(review.id(), review.orderId(), review.level(), review.content()));
    }

    public record ReviewPreview(long id, long orderId, String level, String content) {}
}
