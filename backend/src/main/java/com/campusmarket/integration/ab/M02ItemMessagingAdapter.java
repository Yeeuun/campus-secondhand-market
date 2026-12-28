package com.campusmarket.integration.ab;

import com.campusmarket.m02item.repository.ItemImageRepository;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m05message.service.ItemMessagingQuery;
import org.springframework.stereotype.Component;

/** A/M05 item boundary backed by B's authoritative item row and status lock. */
@Component
public class M02ItemMessagingAdapter implements ItemMessagingQuery {
    private final ItemRepository items;
    private final ItemImageRepository images;

    public M02ItemMessagingAdapter(ItemRepository items, ItemImageRepository images) {
        this.items = items;
        this.images = images;
    }

    @Override public ItemMessagingQuery.Item find(long itemId) {
        com.campusmarket.m02item.entity.Item item = items.findById(itemId);
        return item == null ? null : map(item);
    }

    @Override public ItemMessagingQuery.Item lock(long itemId) {
        com.campusmarket.m02item.entity.Item item = items.findByIdForUpdate(itemId);
        return item == null ? null : map(item);
    }

    private ItemMessagingQuery.Item map(com.campusmarket.m02item.entity.Item item) {
        String thumbnail = images.findByItemId(item.id()).stream()
                .filter(image -> Integer.valueOf(1).equals(image.isCover()))
                .map(com.campusmarket.m02item.entity.ItemImage::url).findFirst()
                .orElseGet(() -> images.findByItemId(item.id()).stream()
                        .map(com.campusmarket.m02item.entity.ItemImage::url).findFirst().orElse(null));
        return new ItemMessagingQuery.Item(item.id(), item.sellerId(), item.title(), item.status(), thumbnail, item.price());
    }
}
