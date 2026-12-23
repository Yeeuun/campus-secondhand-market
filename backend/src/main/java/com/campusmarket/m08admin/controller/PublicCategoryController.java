package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.service.CategoryService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户端公开分类只读接口。
 *
 * <p>前端商品筛选、发布表单与关键词订阅都调用 {@code GET /api/v1/categories}。
 * 该接口只暴露启用中的分类，写操作仍由 {@link CategoryAdminController} 的管理员入口负责。</p>
 */
@RestController
@RequestMapping("/api/v1/categories")
public class PublicCategoryController {
    private final CategoryService categoryService;

    public PublicCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public ApiResponse<List<Category>> listEnabledCategories() {
        return ApiResponse.ok(categoryService.listEnabledCategories());
    }
}
