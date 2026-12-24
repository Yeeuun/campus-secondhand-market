package com.campusmarket.m03search.service;

import com.campusmarket.m02item.dto.ItemCardVO;
import com.campusmarket.m02item.dto.PageResult;
import com.campusmarket.m02item.service.FavoriteQueryPort;
import com.campusmarket.m02item.service.ItemQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m03search.dto.FavoriteVO;
import com.campusmarket.m03search.entity.Favorite;
import com.campusmarket.m03search.repository.FavoriteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * M03 收藏。商品信息通过 M02 的 ItemQueryPort 获取，不直接读写 item / item_image 表；
 * 同时实现 FavoriteQueryPort，供 M02 组装商品详情的 favorited 字段。
 */
@Service
public class FavoriteService implements FavoriteQueryPort {

    private final FavoriteRepository favoriteRepository;
    private final ItemQueryPort itemQueryPort;

    public FavoriteService(FavoriteRepository favoriteRepository, ItemQueryPort itemQueryPort) {
        this.favoriteRepository = favoriteRepository;
        this.itemQueryPort = itemQueryPort;
    }

    /** 幂等：重复收藏不报错。 */
    @Transactional
    public void add(Long userId, Long itemId) {
        if (!itemQueryPort.exists(itemId)) {
            throw new BizException(ErrorCode.ITEM_NOT_FOUND, "商品不存在");
        }
        favoriteRepository.insertIgnore(userId, itemId);
    }

    /** 幂等：未收藏时取消也返回成功。 */
    @Transactional
    public void remove(Long userId, Long itemId) {
        favoriteRepository.delete(userId, itemId);
    }

    public PageResult<FavoriteVO> list(Long userId, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int size = Math.min(Math.max(pageSize, 1), 50);
        long total = favoriteRepository.countByUser(userId);
        if (total == 0) {
            return PageResult.of(Collections.emptyList(), 0, currentPage, size);
        }
        List<Favorite> favorites = favoriteRepository.findPage(userId, (currentPage - 1) * size, size);
        List<Long> itemIds = favorites.stream().map(Favorite::itemId).collect(Collectors.toList());
        Map<Long, ItemCardVO> cards = itemQueryPort.findCardsByIds(itemIds);
        List<FavoriteVO> items = new ArrayList<>(favorites.size());
        for (Favorite favorite : favorites) {
            ItemCardVO card = cards.get(favorite.itemId());
            if (card == null) {
                // 商品已被清理时跳过，避免收藏列表出现空卡片
                continue;
            }
            items.add(new FavoriteVO(card.id(), card.title(), card.price(), card.coverUrl(),
                    card.status(), favorite.createdAt()));
        }
        return PageResult.of(items, total, currentPage, size);
    }

    @Override
    public boolean isFavorited(Long userId, Long itemId) {
        return userId != null && itemId != null && favoriteRepository.exists(userId, itemId);
    }

    @Override
    public List<Long> findFavoriteItemIds(Long userId) {
        return userId == null ? List.of() : favoriteRepository.findItemIdsByUser(userId, 20);
    }

    @Override
    public List<Long> findPopularItemIds(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return favoriteRepository.findPopularItemIds(limit);
    }
}
