package com.campusmarket.m02item.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.service.CategoryService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分类的只读公共查询入口，供 B 侧商品筛选、发布页与关键词订阅页消费。
 *
 * <p>分类的增删改与启停仍由 M08（E）的 /api/v1/admin/categories 负责，这里只读不写库，
 * 避免 B 侧页面直连管理端接口而拿到停用分类。
 */
@RestController
@RequestMapping("/api/v1/categories")
public class CategoryPublicController {

    private final CategoryService categoryService;

    public CategoryPublicController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * 返回可选分类：只含启用分类；父分类已停用的二级分类同样不返回。
     * 顺序沿用 M08 的 level、sort_order、id 排序。
     */
    @GetMapping
    public ApiResponse<List<Category>> listEnabledCategories() {
        List<Category> all = categoryService.listCategories();
        Set<Long> enabledIds = new HashSet<>();
        for (Category category : all) {
            if (category.enabled()) {
                enabledIds.add(category.id());
            }
        }
        List<Category> visible = all.stream()
                .filter(Category::enabled)
                .filter(category -> category.parentId() == null || enabledIds.contains(category.parentId()))
                .toList();
        return ApiResponse.ok(visible);
    }
}