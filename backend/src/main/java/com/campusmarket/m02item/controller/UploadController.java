package com.campusmarket.m02item.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m02item.service.UploadService;
import com.campusmarket.m02item.support.CurrentUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.context.annotation.Profile;

import java.util.HashMap;
import java.util.Map;

/** 图片上传：每次一张，返回相对 URL（数据库只保存相对路径）。 */
@RestController
@RequestMapping("/api/v1/uploads")
@Profile("m02-standalone")
public class UploadController {

    private final UploadService uploadService;
    private final CurrentUser currentUser;

    public UploadController(UploadService uploadService, CurrentUser currentUser) {
        this.uploadService = uploadService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("usage") String usage,
            HttpSession session) {
        currentUser.requireUserId(session);
        String url = uploadService.store(file, usage);
        Map<String, String> data = new HashMap<>();
        data.put("url", url);
        data.put("usage", usage);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(data));
    }
}
