package com.campusmarket.m08admin.service;

import com.campusmarket.m08admin.dto.AuditLogView;
import com.campusmarket.m08admin.dto.CategoryRequest;
import com.campusmarket.m08admin.dto.CategoryStatusRequest;
import com.campusmarket.m08admin.dto.PageResult;
import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m08admin.repository.CategoryRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {
    private static final List<String> FORBIDDEN_CATEGORY_TERMS = List.of("交友", "约会", "相亲", "恋爱");
    private final CategoryRepository categoryRepository;
    private final AuditLogRepository auditLogRepository;

    public CategoryService(CategoryRepository categoryRepository, AuditLogRepository auditLogRepository) {
        this.categoryRepository = categoryRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public List<Category> listCategories() {
        return categoryRepository.findAll();
    }

    /** 用户端只读分类（仅启用中的分类），供商品筛选与关键词订阅使用。 */
    public List<Category> listEnabledCategories() {
        return categoryRepository.findEnabled();
    }

    @Transactional
    public Category createCategory(long actorId, CategoryRequest request) {
        String name = normalizeAndValidateName(request.name());
        Long parentId = request.parentId();
        int level = validateParent(parentId, null, request.enabled());
        ensureUniqueSibling(parentId, name, null);
        try {
            long id = categoryRepository.insert(parentId, name, level, request.sortOrder(), request.enabled());
            auditLogRepository.append(actorId, "category", id, "CATEGORY_CREATED", request.reason().trim());
            return categoryRepository.findById(id).orElseThrow();
        } catch (DuplicateKeyException exception) {
            throw duplicateCategoryName();
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Category updateCategory(long actorId, long id, CategoryRequest request) {
        Category current = requireCategory(id);
        String name = normalizeAndValidateName(request.name());
        Long parentId = request.parentId();
        int level = validateParent(parentId, id, request.enabled());
        if (categoryRepository.hasChildren(id)) {
            if (parentId != null) {
                throw new AdminApiException(HttpStatus.CONFLICT, "CATEGORY_HAS_CHILDREN", "含有子分类的一级分类不能移动到其他分类下。");
            }
            if (!request.enabled() && categoryRepository.hasEnabledChildren(id)) {
                throw new AdminApiException(HttpStatus.CONFLICT, "CATEGORY_HAS_ACTIVE_CHILDREN", "请先停用该分类下的二级分类，再停用一级分类。");
            }
            level = 1;
        }
        ensureUniqueSibling(parentId, name, id);
        try {
            categoryRepository.update(id, parentId, name, level, request.sortOrder(), request.enabled());
            String action = current.enabled() != request.enabled()
                    ? (request.enabled() ? "CATEGORY_ENABLED" : "CATEGORY_DISABLED")
                    : "CATEGORY_UPDATED";
            auditLogRepository.append(actorId, "category", id, action, request.reason().trim());
            return categoryRepository.findById(id).orElseThrow();
        } catch (DuplicateKeyException exception) {
            throw duplicateCategoryName();
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Category updateStatus(long actorId, long id, CategoryStatusRequest request) {
        Category current = requireCategory(id);
        if (request.enabled()) {
            validateParent(current.parentId(), id, true);
        }
        if (current.level() == 1 && !request.enabled() && categoryRepository.hasEnabledChildren(id)) {
            throw new AdminApiException(HttpStatus.CONFLICT, "CATEGORY_HAS_ACTIVE_CHILDREN", "请先停用该分类下的二级分类，再停用一级分类。");
        }
        categoryRepository.updateEnabled(id, request.enabled());
        String action = request.enabled() ? "CATEGORY_ENABLED" : "CATEGORY_DISABLED";
        auditLogRepository.append(actorId, "category", id, action, request.reason().trim());
        return categoryRepository.findById(current.id()).orElseThrow();
    }

    public PageResult<AuditLogView> listAuditLogs(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "页码必须大于 0，分页大小须在 1 到 100 之间。");
        }
        long total = auditLogRepository.count();
        int offset = Math.toIntExact(Math.min((long) (page - 1) * size, Integer.MAX_VALUE));
        return new PageResult<>(auditLogRepository.findPage(size, offset), page, size, total);
    }

    private Category requireCategory(long id) {
        return categoryRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AdminApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "分类不存在。"));
    }

    private int validateParent(Long parentId, Long categoryId, boolean enabled) {
        if (parentId == null) {
            return 1;
        }
        if (categoryId != null && parentId.equals(categoryId)) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORY_PARENT", "分类不能设置自己为父分类。");
        }
        Category parent = categoryRepository.findByIdForUpdate(parentId)
                .orElseThrow(() -> new AdminApiException(HttpStatus.BAD_REQUEST, "PARENT_CATEGORY_NOT_FOUND", "父分类不存在。"));
        if (parent.level() != 1) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "CATEGORY_DEPTH_EXCEEDED", "分类最多支持两级，二级分类不能继续添加子分类。");
        }
        if (enabled && !parent.enabled()) {
            throw new AdminApiException(HttpStatus.CONFLICT, "PARENT_CATEGORY_DISABLED", "父分类已停用，不能启用其二级分类。");
        }
        return 2;
    }

    private String normalizeAndValidateName(String input) {
        String name = input.trim();
        String normalized = name.toLowerCase(Locale.ROOT);
        if (FORBIDDEN_CATEGORY_TERMS.stream().anyMatch(normalized::contains)) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "CATEGORY_PURPOSE_FORBIDDEN", "分类名称不能用于交友或约会用途。");
        }
        return name;
    }

    private void ensureUniqueSibling(Long parentId, String name, Long excludingId) {
        if (categoryRepository.existsSiblingName(parentId, name, excludingId)) {
            throw duplicateCategoryName();
        }
    }

    private AdminApiException duplicateCategoryName() {
        return new AdminApiException(HttpStatus.CONFLICT, "CATEGORY_NAME_EXISTS", "同级分类名称已存在。");
    }
}
