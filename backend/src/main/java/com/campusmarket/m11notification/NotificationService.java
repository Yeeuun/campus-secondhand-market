package com.campusmarket.m11notification;

import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m13block.service.BlockService;
import java.util.List;
import java.util.TreeSet;
import java.util.HashSet;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    public static final String SUBSCRIPTION_MATCH = "subscription_match";
    private final NotificationRepository notifications;
    private final CurrentUserService current;
    private final UserDirectoryService users;
    private final BlockService blocks;

    public NotificationService(NotificationRepository notifications, CurrentUserService current,
                               UserDirectoryService users, BlockService blocks) {
        this.notifications = notifications; this.current = current; this.users = users; this.blocks = blocks;
    }

    /**
     * B calls this inside the item publishing transaction, after locking the item row.
     * Acquires recipient and seller user rows in ascending order before checking blocks.
     * Returns false for own items, blocked parties, and repeated item matches.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean notifySubscriptionMatch(long recipientId, long sellerId, long itemId, String itemTitle) {
        if (recipientId <= 0 || sellerId <= 0 || itemId <= 0 || itemTitle == null || itemTitle.isBlank())
            throw new IllegalArgumentException("Invalid subscription match");
        return notifySubscriptionMatches(sellerId, itemId, itemTitle, List.of(recipientId)) > 0;
    }

    /** Caller must prelock the seller and all recipients in ascending ID order before any seller lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int notifySubscriptionMatches(long sellerId, long itemId, String itemTitle, List<Long> recipientIds) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly())
            throw new IllegalStateException("A writable publishing transaction is required");
        if (sellerId <= 0 || itemId <= 0 || itemTitle == null || itemTitle.isBlank() || recipientIds == null)
            throw new IllegalArgumentException("Invalid subscription match");
        var recipients = new TreeSet<Long>();
        for (Long id : recipientIds) if (id != null && id > 0 && id != sellerId) recipients.add(id);
        if (recipients.isEmpty()) return 0;
        var all = new TreeSet<>(recipients);
        all.add(sellerId);
        var active = new HashSet<Long>();
        for (long id : all) {
            if (users.find(id) == null) continue;
            var user = users.lock(id);
            if (user != null && "active".equals(user.status())) active.add(id);
        }
        if (!active.contains(sellerId)) return 0;
        var blocked = blocks.blockedRelations(sellerId, recipients);
        String bounded = itemTitle.strip();
        int points = bounded.codePointCount(0, bounded.length());
        if (points > 80) bounded = bounded.substring(0, bounded.offsetByCodePoints(0, 80));
        int inserted = 0;
        for (long recipient : recipients) {
            if (active.contains(recipient) && !blocked.contains(recipient)
                    && notifications.insert(recipient, SUBSCRIPTION_MATCH, "订阅商品上新",
                    "您关注的商品「" + bounded + "」已上架，点击查看详情。", "item", itemId)) inserted++;
        }
        return inserted;
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public NotificationViews.Page list(Long beforeId, int limit) {
        long actor = current.requireCurrentUserId();
        if (beforeId != null && beforeId <= 0 || limit < 1 || limit > 100) throw invalid();
        var rows = notifications.list(actor, beforeId == null ? Long.MAX_VALUE : beforeId, limit + 1);
        boolean more = rows.size() > limit;
        var items = more ? List.copyOf(rows.subList(0, limit)) : List.copyOf(rows);
        return new NotificationViews.Page(items, more ? items.get(items.size() - 1).id() : null,
                notifications.unread(actor));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void read(long id) {
        long actor = current.requireCurrentUserId();
        if (id <= 0) throw invalid();
        if (!notifications.owns(actor, id)) throw new NotificationException(404, "NOTIFICATION_NOT_FOUND", "通知不存在");
        notifications.read(actor, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int readAll() { return notifications.readAll(current.requireCurrentUserId()); }

    private static NotificationException invalid() {
        return new NotificationException(400, "INVALID_INPUT", "请求参数不合法");
    }
}
