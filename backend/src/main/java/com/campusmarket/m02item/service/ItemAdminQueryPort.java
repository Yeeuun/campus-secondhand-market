package com.campusmarket.m02item.service;

import com.campusmarket.m02item.entity.Item;
import java.util.List;

/** Read-only item facts for the M08 moderation queue. */
public interface ItemAdminQueryPort {
    List<Item> listForAdminAudit();
    String findAdminCoverUrl(long itemId);
}
