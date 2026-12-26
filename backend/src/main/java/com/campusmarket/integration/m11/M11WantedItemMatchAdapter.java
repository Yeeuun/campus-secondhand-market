package com.campusmarket.integration.m11;

import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m11wanted.WantedItemMatchPort;
import java.util.List;
import org.springframework.stereotype.Component;

/** M11 求购撮合读取在售商品的适配器：只调用 M02 的 ItemRepository 公开查询。 */
@Component
public class M11WantedItemMatchAdapter implements WantedItemMatchPort {

    private final ItemRepository itemRepository;

    public M11WantedItemMatchAdapter(ItemRepository itemRepository) {
        this.itemRepository = itemRepository;
    }

    @Override
    public List<ItemMatch> findOnSaleItems(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 400);
        return itemRepository.findOnSaleMatchCandidates(safeLimit).stream()
                .map(candidate -> new ItemMatch(
                        candidate.id(),
                        candidate.sellerId(),
                        candidate.categoryId(),
                        candidate.title(),
                        candidate.description(),
                        candidate.price(),
                        candidate.condition(),
                        candidate.createdAt(),
                        candidate.coverUrl()))
                .toList();
    }
}