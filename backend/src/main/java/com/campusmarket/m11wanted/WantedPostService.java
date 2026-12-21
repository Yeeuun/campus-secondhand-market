package com.campusmarket.m11wanted;

import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用户侧求购帖服务：发布、编辑、展示、本人关闭与重开。
 * 状态边界：open ↔ closed 仅本人可切换；off_shelf 由管理员处置，用户入口不能编辑、关闭或重开。
 */
@Service
public class WantedPostService {

    public static final int MAX_TITLE_LENGTH = 40;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");

    private final WantedPostRepository repository;
    private final ObjectProvider<CategoryQueryPort> categories;

    public WantedPostService(WantedPostRepository repository, ObjectProvider<CategoryQueryPort> categories) {
        this.repository = repository;
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public List<WantedPostVO> listOpen() {
        return repository.listOpen().stream().map(this::toVO).toList();
    }

    @Transactional(readOnly = true)
    public List<WantedPostVO> listMine(Long userId) {
        return repository.listByBuyer(userId).stream().map(this::toVO).toList();
    }

    @Transactional(readOnly = true)
    public WantedPostVO detail(Long id) {
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO create(Long userId, WantedPostRequest request) {
        Normalized normalized = validate(request);
        ensureCategoryExists(normalized.categoryId());
        long id = repository.insert(userId, normalized.categoryId(), normalized.title(),
                normalized.maxPrice(), normalized.description());
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO update(Long userId, Long id, WantedPostRequest request) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能编辑");
        }
        Normalized normalized = validate(request);
        ensureCategoryExists(normalized.categoryId());
        int updated = repository.updateContent(id, userId, normalized.categoryId(), normalized.title(),
                normalized.maxPrice(), normalized.description());
        if (updated == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    @Transactional
    public WantedPostVO close(Long userId, Long id) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能关闭");
        }
        if (WantedPost.STATUS_CLOSED.equals(existing.status())) {
            return toVO(existing);
        }
        if (repository.closeByOwner(id, userId) == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    /**
     * 用户重开仅允许本人 closed → open。
     * 管理员处置后的 off_shelf 不会被条件更新命中，并明确返回 409 状态冲突。
     */
    @Transactional
    public WantedPostVO reopen(Long userId, Long id) {
        WantedPost existing = lockOwned(userId, id);
        if (WantedPost.STATUS_OFF_SHELF.equals(existing.status())) {
            throw new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能重新开启");
        }
        if (WantedPost.STATUS_OPEN.equals(existing.status())) {
            return toVO(existing);
        }
        if (repository.reopenByOwner(id, userId) == 0) {
            throw conflictAfterFailedUpdate(id);
        }
        return toVO(requireById(id));
    }

    private WantedPost lockOwned(Long userId, Long id) {
        WantedPost existing = repository.findByIdForUpdate(id);
        if (existing == null) {
            throw new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        if (!existing.buyerId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能操作本人发布的求购帖");
        }
        return existing;
    }

    private WantedPost requireById(Long id) {
        WantedPost post = repository.findById(id);
        if (post == null) {
            throw new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        return post;
    }

    private BizException conflictAfterFailedUpdate(Long id) {
        WantedPost latest = repository.findById(id);
        if (latest == null) {
            return new BizException(ErrorCode.WANTED_POST_NOT_FOUND, "求购帖不存在");
        }
        if (WantedPost.STATUS_OFF_SHELF.equals(latest.status())) {
            return new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖已被管理员下架，不能重新开启");
        }
        return new BizException(ErrorCode.WANTED_POST_STATE_CONFLICT, "求购帖状态已变化，请刷新后重试");
    }

    private void ensureCategoryExists(Long categoryId) {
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

    private Normalized validate(WantedPostRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购参数不能为空");
        }
        String title = request.title() == null ? "" : request.title().trim();
        if (title.length() < 2 || title.length() > MAX_TITLE_LENGTH) {
            throw new BizException(ErrorCode.INVALID_INPUT, "标题需 2 至 " + MAX_TITLE_LENGTH + " 个字符");
        }
        Long categoryId = request.categoryId();
        if (categoryId == null || categoryId < 1) {
            throw new BizException(ErrorCode.INVALID_INPUT, "分类 ID 必须为正整数");
        }
        BigDecimal maxPrice = request.maxPrice();
        if (maxPrice == null) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格不能为空");
        }
        if (maxPrice.signum() < 0 || maxPrice.compareTo(MAX_PRICE) > 0) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格超出允许范围");
        }
        if (maxPrice.stripTrailingZeros().scale() > 2) {
            throw new BizException(ErrorCode.INVALID_INPUT, "预算价格最多两位小数");
        }
        String description = request.description() == null ? "" : request.description().trim();
        if (description.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购描述不能为空");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new BizException(ErrorCode.INVALID_INPUT, "求购描述不得超过 " + MAX_DESCRIPTION_LENGTH + " 字");
        }
        return new Normalized(title, categoryId, maxPrice, description);
    }

    private WantedPostVO toVO(WantedPost post) {
        return new WantedPostVO(post.id(), post.buyerId(), post.categoryId(), findCategoryName(post.categoryId()),
                post.title(), post.maxPrice(), post.description(), post.status(),
                post.createdAt(), post.updatedAt());
    }

    private String findCategoryName(Long categoryId) {
        CategoryQueryPort port = categories.getIfAvailable();
        if (port == null) {
            return null;
        }
        try {
            return port.findName(categoryId);
        } catch (RuntimeException failure) {
            return null;
        }
    }

    private record Normalized(String title, Long categoryId, BigDecimal maxPrice, String description) {
    }
}