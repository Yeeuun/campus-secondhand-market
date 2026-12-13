package com.campusmarket.m05message.service;

/** B implements this boundary. No item repository or HTTP call belongs in M05. */
public interface ItemMessagingQuery {
    record Item(long id, long sellerId, String title, String status) {}
    Item find(long itemId);
    /** Return current state under a row lock held until the caller's transaction commits.
     * B's off-shelf writes must use the same item lock. */
    Item lock(long itemId);
}
