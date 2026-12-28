package com.campusmarket.m06review.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m06review.entity.Review;
import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m06review.dto.Eligibility;
import com.campusmarket.m06review.service.ReviewService;
import com.campusmarket.integration.abcd.support.ActorPort;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {
    private final ActorPort actors;
    private final ReviewService reviews;
    public ReviewController(ActorPort actors,ReviewService reviews) {this.actors=actors;this.reviews=reviews;}
    @PostMapping("/reviews") @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Review> submitReview(@RequestBody ReviewInput input,HttpServletRequest req) { return ApiResponse.ok(reviews.submit(actors.requireUser(req),input)); }
    @GetMapping("/reviews")
    ApiResponse<Page<Review>> list(@RequestParam(required=false) Long itemId,@RequestParam(required=false) Long userId,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int pageSize) {return ApiResponse.ok(reviews.list(itemId,userId,page,pageSize));}
    @GetMapping("/reviews/eligibility")
    ApiResponse<Eligibility> eligibility(@RequestParam long orderId,HttpServletRequest req) {return ApiResponse.ok(reviews.eligibility(actors.requireUser(req),orderId));}
}
