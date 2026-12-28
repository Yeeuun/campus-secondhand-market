package com.campusmarket.integration.m08;

import com.campusmarket.m02item.service.CategoryQueryPort;
import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.service.CategoryService;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * M08（分类维护）提供给 B 的只读分类契约实现。
 *
 * <p>存在性口径与公共分类接口保持一致：分类自身启用、且父分类启用才算可用；
 * 目录里存在的停用分类、父分类已停用的子分类一律视为不可用。</p>
 *
 * <p>分类属于弱一致性参考数据，不是安全边界：M08 未初始化（分类表为空）或查询异常时放行并告警，
 * 避免因配置缺失导致全站无法发布商品/求购；分类已配置时按上述口径严格校验。</p>
 */
@Component
public class M08CategoryQueryAdapter implements CategoryQueryPort {

    private static final Logger log = LoggerFactory.getLogger(M08CategoryQueryAdapter.class);

    private final CategoryService categoryService;

    public M08CategoryQueryAdapter(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public boolean exists(Long categoryId) {
        if (categoryId == null) {
            return false;
        }
        List<Category> all = loadCategories();
        if (all.isEmpty()) {
            // 分类未初始化：放行，避免把“M08 没配分类”变成“谁都不能发布”
            return true;
        }
        Optional<Category> target = all.stream()
                .filter(category -> categoryId.equals(category.id()))
                .findFirst();
        if (target.isEmpty()) {
            return false;
        }
        Category category = target.get();
        if (!category.enabled()) {
            return false;
        }
        if (category.parentId() == null) {
            return true;
        }
        return all.stream()
                .filter(parent -> category.parentId().equals(parent.id()))
                .findFirst()
                .map(Category::enabled)
                .orElse(true);
    }

    @Override
    public String findName(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        return loadCategories().stream()
                .filter(category -> categoryId.equals(category.id()))
                .map(Category::name)
                .findFirst()
                .orElse(null);
    }

    /** 分类量级很小（几十条），直接走 M08 公开查询；异常时按“不可用”放行并告警。 */
    private List<Category> loadCategories() {
        try {
            List<Category> all = categoryService.listCategories();
            return all == null ? List.of() : all;
        } catch (RuntimeException failure) {
            log.warn("分类查询不可用，本次跳过分类校验: {}", failure.toString());
            return List.of();
        }
    }
}