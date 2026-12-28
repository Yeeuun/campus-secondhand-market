package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.dto.UserBanRequest;
import com.campusmarket.m08admin.dto.UserBanResponse;
import com.campusmarket.m08admin.service.UserBanService;
import com.campusmarket.m01auth.service.UserDirectoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.List;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
public class UserBanController {
    private final UserBanService bans;
    private final UserDirectoryService users;

    public UserBanController(UserBanService bans, UserDirectoryService users) { this.bans = bans; this.users = users; }

    @GetMapping
    public ApiResponse<List<UserDirectoryService.AdminUser>> list() {
        return ApiResponse.ok(users.listForAdmin());
    }

    @PutMapping("/{id}/ban")
    public ApiResponse<UserBanResponse> ban(@PathVariable long id, @Valid @RequestBody UserBanRequest request) {
        return ApiResponse.ok(bans.ban(id, request.reason()));
    }

    @PutMapping("/{id}/unban")
    public ApiResponse<UserBanResponse> unban(@PathVariable long id, @Valid @RequestBody UserBanRequest request) {
        return ApiResponse.ok(bans.unban(id, request.reason()));
    }
}
