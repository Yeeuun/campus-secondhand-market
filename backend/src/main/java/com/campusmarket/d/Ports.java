package com.campusmarket.d;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;

/** Team adapters. Domain services never read A/B/C private entities directly. */
public final class Ports {
    private Ports() {}
    public interface ActorPort {
        long requireUser(HttpServletRequest request);
        void requireCsrf(HttpServletRequest request);
    }
    public interface OrderPort {
        /** Must lock the shared order row in the caller's transaction. */
        Domain.Order lock(long orderId);
        /** Ascending id cursor; completed and missing either side's review. No OFFSET. */
        List<Long> overdueIds(LocalDateTime cutoff, long afterId, int limit);
    }
    public interface ImagePort {
        /** Fail closed unless every relative URL belongs to owner and usage=review. */
        void requireOwnedReviewImages(long ownerId, List<String> urls);
    }
    public interface TargetPort {
        /** Check existence, order participation and association of an optional order. */
        void validate(long reporterId, String type, long targetId, Long orderId);
    }
    public interface ReportQueue {
        Domain.Page<Domain.Report> pending(String status, int page, int pageSize);
        /** E must invoke within its own admin-authorized transaction with audit logging. */
        Domain.Report resolve(long reportId, String status, String resolution);
    }
}
