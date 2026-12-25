package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m06review.service.ReviewModerationService;
import com.campusmarket.m08admin.service.AdminActorResolver;
import com.campusmarket.m08admin.service.AdminApiException;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m06review.repository.JdbcReviewRepository.ModerationReview;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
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

    @GetMapping
    public ApiResponse<Page<ModerationReview>> list(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "") String keyword) {
        actors.requireAdminId();
        if (page < 1 || size < 1 || size > 100 || !java.util.Set.of("all", "visible", "hidden").contains(status)
                || keyword.length() > 100 || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "评价筛选参数无效");
        }
        return ApiResponse.ok(reviews.listForModeration(status, keyword.strip(), size, (page - 1) * size));
    }

    @GetMapping("/{id}")
    public ApiResponse<ReviewPreview> find(@PathVariable long id) {
        actors.requireAdminId();
        var review = reviews.require(id);
        return ApiResponse.ok(new ReviewPreview(review.id(), review.orderId(), review.level(), review.content(),
                reviews.isHidden(id)));
    }

    public record ReviewPreview(long id, long orderId, String level, String content, boolean hidden) {}
}
