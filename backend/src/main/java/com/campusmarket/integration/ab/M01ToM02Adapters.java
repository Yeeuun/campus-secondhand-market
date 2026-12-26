package com.campusmarket.integration.ab;

import com.campusmarket.m01auth.service.ProfileQueries;
import com.campusmarket.m01auth.service.UserDirectoryService;
import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.service.ItemService;
import com.campusmarket.m02item.service.UserQueryPort;
import com.campusmarket.m02item.service.ConversationPort;
import org.springframework.stereotype.Component;

import java.util.List;

/** Small in-process adapters joining the A profile contracts to B-owned item services. */
public final class M01ToM02Adapters {
    private M01ToM02Adapters() { }

    @Component
    public static class ProfileItems implements ProfileQueries.Items {
        private final ItemService items;
        public ProfileItems(ItemService items) { this.items = items; }
        @Override public ProfileQueries.Section findOnSale(long userId) { return section(userId, "on_sale"); }
        @Override public ProfileQueries.Section findSold(long userId) { return section(userId, "sold"); }
        private ProfileQueries.Section section(long userId, String status) {
            List<ItemCardVO> cards = items.listBySeller(userId, status, 1, 50).items();
            List<ProfileItem> result = cards.stream().map(item -> new ProfileItem(item.id(), item.title(),
                    item.price(), item.coverUrl(), item.status())).toList();
            return new ProfileQueries.Section("AVAILABLE", result);
        }
    }

    public record ProfileItem(Long id, String title, java.math.BigDecimal price, String thumbnailUrl, String status) { }

    @Component
    public static class SellerProfileAdapter implements UserQueryPort {
        private final UserDirectoryService users;
        public SellerProfileAdapter(UserDirectoryService users) { this.users = users; }
        @Override public UserQueryPort.SellerProfile findSeller(Long userId) {
            var user = users.find(userId);
            return user == null ? null : new UserQueryPort.SellerProfile(user.id(), user.nickname(), user.avatarUrl());
        }
    }

    /** A computes read-only state from current item and account state on every message write. */
    @Component
    public static class DynamicConversationState implements ConversationPort {
        @Override public void markReadOnlyByItem(Long itemId) { /* No permanent flag: M05 checks live state. */ }
    }
}
