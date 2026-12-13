package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.dto.AuditLogView;
import com.campusmarket.m08admin.dto.CategoryRequest;
import com.campusmarket.m08admin.dto.CategoryStatusRequest;
import com.campusmarket.m08admin.dto.PageResult;
import com.campusmarket.m08admin.entity.Category;
import com.campusmarket.m08admin.service.AdminActorResolver;
import com.campusmarket.m08admin.service.CategoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class CategoryAdminController {
    private final CategoryService categoryService;
    private final AdminActorResolver actorResolver;

    public CategoryAdminController(CategoryService categoryService, AdminActorResolver actorResolver) {
        this.categoryService = categoryService;
        this.actorResolver = actorResolver;
    }

    @GetMapping("/categories")
    public ApiResponse<List<Category>> listCategories() {
        return ApiResponse.ok(categoryService.listCategories());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Category> createCategory(
            @Valid @RequestBody CategoryRequest request,
            HttpServletRequest servletRequest) {
        return ApiResponse.ok(categoryService.createCategory(actorResolver.requireAdminId(servletRequest), request));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<Category> updateCategory(
            @PathVariable long id,
            @Valid @RequestBody CategoryRequest request,
            HttpServletRequest servletRequest) {
        return ApiResponse.ok(categoryService.updateCategory(actorResolver.requireAdminId(servletRequest), id, request));
    }

    @PatchMapping("/categories/{id}/status")
    public ApiResponse<Category> updateCategoryStatus(
            @PathVariable long id,
            @Valid @RequestBody CategoryStatusRequest request,
            HttpServletRequest servletRequest) {
        return ApiResponse.ok(categoryService.updateStatus(actorResolver.requireAdminId(servletRequest), id, request));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<PageResult<AuditLogView>> listAuditLogs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(categoryService.listAuditLogs(page, size));
    }
}
