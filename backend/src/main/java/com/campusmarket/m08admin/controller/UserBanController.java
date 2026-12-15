package com.campusmarket.m08admin.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m08admin.dto.UserBanRequest;
import com.campusmarket.m08admin.dto.UserBanResponse;
import com.campusmarket.m08admin.service.UserBanService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
public class UserBanController {
    private final UserBanService bans;

    public UserBanController(UserBanService bans) { this.bans = bans; }

    @PutMapping("/{id}/ban")
    public ApiResponse<UserBanResponse> ban(@PathVariable long id, @Valid @RequestBody UserBanRequest request) {
        return ApiResponse.ok(bans.ban(id, request.reason()));
    }
}
