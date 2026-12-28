package com.campusmarket.m03search.service;

import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m03search.dto.SubscriptionRequest;
import com.campusmarket.m03search.dto.SubscriptionVO;
import com.campusmarket.m03search.entity.KeywordSubscription;
import com.campusmarket.m03search.repository.KeywordSubscriptionRepository;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 关键词订阅管理（M03）：列表、新增、更新、删除。
 * 每个用户最多 10 个关键词；同一用户的关键词忽略大小写、全半角后不可重复；
 * 分类与价格过滤条件可选，分类存在性通过 M02 的分类查询端口校验（未接入时跳过）。
 */
@Service
public class KeywordSubscriptionService {

    public static final int MAX_SUBSCRIPTIONS_PER_USER = 10;
    public static final int MAX_KEYWORD_LENGTH = 30;
    private static final BigDecimal MAX_PRICE_LIMIT = new BigDecimal("99999.99");

    private final KeywordSubscriptionRepository repository;
    private final ObjectProvider<CategoryQueryPort> categories;

    public KeywordSubscriptionService(KeywordSubscriptionRepository repository,
                                      ObjectProvider<CategoryQueryPort> categories) {
        this.repository = repository;
        this.categories = categories;
    }

    public List<SubscriptionVO> list(Long userId) {
        return repository.findByUserId(userId).stream().map(KeywordSubscriptionService::toVO).toList();
    }

    @Transactional
    public SubscriptionVO create(Long userId, SubscriptionRequest request) {
        Normalized normalized = validate(request);
        if (repository.countByUser(userId) >= MAX_SUBSCRIPTIONS_PER_USER) {
            throw new BizException(ErrorCode.INVALID_INPUT,
                    "每个用户最多订阅 " + MAX_SUBSCRIPTIONS_PER_USER + " 个关键词");
        }
        ensureKeywordUnique(userId, normalized.keyword, null);
        ensureCategoryExists(normalized.categoryId);
        boolean enabled = request.enabled() == null || request.enabled();
        long id;
        try {
            id = repository.insert(userId, normalized.keyword, normalized.categoryId, normalized.maxPrice, enabled);
        } catch (DuplicateKeyException duplicate) {
            throw new BizException(ErrorCode.INVALID_INPUT, "已订阅该关键词，请勿重复添加");
        }
        return toVO(requireById(id));
    }

    @Transactional
    public SubscriptionVO update(Long userId, Long id, SubscriptionRequest request) {
        KeywordSubscription existing = requireOwned(userId, id);
        Normalized normalized = validate(request);
        ensureKeywordUnique(userId, normalized.keyword, id);
        ensureCategoryExists(normalized.categoryId);
        boolean enabled = request.enabled() == null ? existing.enabled() : request.enabled();
        try {
            int updated = repository.update(id, userId, normalized.keyword, normalized.categoryId,
                    normalized.maxPrice, enabled);
            if (updated == 0) {
                throw new BizException(ErrorCode.SUBSCRIPTION_NOT_FOUND, "订阅不存在或无权访问");
            }
        } catch (DuplicateKeyException duplicate) {
            throw new BizException(ErrorCode.INVALID_INPUT, "已订阅该关键词，请勿重复添加");
        }
        return toVO(requireById(id));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        KeywordSubscription existing = repository.findById(id);
        if (existing == null) {
            return; // 幂等：重复删除视为成功
        }
        if (!userId.equals(existing.userId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能删除本人的关键词订阅");
        }
        repository.delete(id, userId);
    }

    private KeywordSubscription requireOwned(Long userId, Long id) {
        KeywordSubscription existing = requireById(id);
        if (!userId.equals(existing.userId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能修改本人的关键词订阅");
        }
        return existing;
    }

    private KeywordSubscription requireById(Long id) {
        KeywordSubscription subscription = repository.findById(id);
        if (subscription == null) {
            throw new BizException(ErrorCode.SUBSCRIPTION_NOT_FOUND, "订阅不存在或无权访问");
        }
        return subscription;
    }

    private void ensureKeywordUnique(Long userId, String keyword, Long excludeId) {
        String normalized = normalizeKeyword(keyword).toLowerCase(Locale.ROOT);
        for (KeywordSubscription item : repository.findByUserId(userId)) {
            if (excludeId != null && excludeId.equals(item.id())) {
                continue;
            }
            if (normalizeKeyword(item.keyword()).toLowerCase(Locale.ROOT).equals(normalized)) {
                throw new BizException(ErrorCode.INVALID_INPUT, "已订阅该关键词，请勿重复添加");
            }
        }
    }

    private void ensureCategoryExists(Long categoryId) {
        if (categoryId == null) {
            return;
        }
        CategoryQueryPort port = categories.getIfAvailable();
        if (port == null) {
            return;
        }
        try {
            if (!port.exists(categoryId)) {
                throw new BizException(ErrorCode.CATEGORY_NOT_FOUND, "分类不存在");
            }
        } catch (BizException notFound) {
            throw notFound;
        } catch (RuntimeException failure) {
            throw new BizException(ErrorCode.DEPENDENCY_UNAVAILABLE, "无法校验分类，请稍后重试");
        }
    }

    private Normalized validate(SubscriptionRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.INVALID_INPUT, "订阅参数不能为空");
        }
        String keyword = normalizeKeyword(request.keyword());
        if (keyword.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_INPUT, "关键词不能为空");
        }
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw new BizException(ErrorCode.INVALID_INPUT, "关键词不得超过 " + MAX_KEYWORD_LENGTH + " 个字符");
        }
        Long categoryId = request.categoryId();
        if (categoryId != null && categoryId < 1) {
            throw new BizException(ErrorCode.INVALID_INPUT, "分类 ID 必须为正整数");
        }
        BigDecimal maxPrice = request.maxPrice();
        if (maxPrice != null) {
            if (maxPrice.signum() < 0) {
                throw new BizException(ErrorCode.INVALID_INPUT, "最高价不得小于 0");
            }
            if (maxPrice.compareTo(MAX_PRICE_LIMIT) > 0) {
                throw new BizException(ErrorCode.INVALID_INPUT, "最高价不得超过 99999.99");
            }
            if (maxPrice.stripTrailingZeros().scale() > 2) {
                throw new BizException(ErrorCode.INVALID_INPUT, "最高价最多两位小数");
            }
        }
        return new Normalized(keyword, categoryId, maxPrice);
    }

    static String normalizeKeyword(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        return normalized.replaceAll("[\\s\\u3000]+", " ").trim();
    }

    private static SubscriptionVO toVO(KeywordSubscription item) {
        return new SubscriptionVO(item.id(), item.keyword(), item.categoryId(), item.maxPrice(),
                item.enabled(), item.createdAt(), item.updatedAt());
    }

    private record Normalized(String keyword, Long categoryId, BigDecimal maxPrice) {
    }
}