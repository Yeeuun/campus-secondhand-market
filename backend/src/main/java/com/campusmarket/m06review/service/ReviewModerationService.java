package com.campusmarket.m06review.service;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m06review.entity.Review;
import com.campusmarket.m06review.repository.JdbcReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

/** M06 owns review visibility. M09 must not update the review table directly. */
@Service
public class ReviewModerationService {
    private final JdbcReviewRepository reviews;
    public ReviewModerationService(JdbcReviewRepository reviews) { this.reviews = reviews; }
    public Review require(long id) {
        var review = reviews.findById(id);
        if (review == null) throw new BusinessException(404, "REVIEW_NOT_FOUND", "评价不存在");
        return review;
    }
    public List<Review> history(long after, int limit) { return reviews.history(after, limit); }
    public boolean isHidden(long id) { return reviews.isHidden(id); }
    public com.campusmarket.integration.abcd.support.Page<JdbcReviewRepository.ModerationReview> listForModeration(
            String status, String keyword, int size, int offset) {
        return reviews.listForModeration(status, keyword, size, offset);
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hide(long id, LocalDateTime now) { return reviews.hide(id, now); }
}
