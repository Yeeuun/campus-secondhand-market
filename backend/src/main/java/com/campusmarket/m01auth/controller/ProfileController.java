package com.campusmarket.m01auth.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.dto.SelfProfile;
import com.campusmarket.m01auth.service.ProfileService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class ProfileController {
    private final ProfileService profiles;
    public ProfileController(ProfileService profiles) { this.profiles=profiles; }
    @GetMapping("/me") public ApiResponse<SelfProfile> me() { return ApiResponse.ok(profiles.me()); }
    @PatchMapping("/me") public ApiResponse<SelfProfile> patch(@RequestBody Map<String,JsonNode> fields) { return ApiResponse.ok(profiles.patch(fields)); }
    @GetMapping("/{id}/profile") public ApiResponse<ProfileService.PublicProfile> profile(@PathVariable long id) { return ApiResponse.ok(profiles.profile(id)); }
}
