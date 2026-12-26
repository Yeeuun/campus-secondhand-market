package com.campusmarket.m09credit.service;

import com.campusmarket.m06review.service.ReviewModerationService;
import org.springframework.stereotype.Service;

/** Explicit deployment operation, not run at startup. Pause writes and process pages in id order.
 * A retry is safe; every event is committed by CreditService in its own transaction.
 */
@Service
public class CreditBackfillService {
    private final ReviewModerationService reviews;
    private final CreditService credit;
    public CreditBackfillService(ReviewModerationService reviews, CreditService credit) { this.reviews = reviews; this.credit = credit; }
    public long page(long afterId) {
        long last = afterId;
        for (var review : reviews.history(afterId, 100)) { credit.reviewCreated(review); last = review.id(); }
        return last;
    }
}
