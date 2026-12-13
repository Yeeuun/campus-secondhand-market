package com.campusmarket.m01auth.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.*;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/uploads")
public class UploadController {
    private final AvatarService avatars;
    private final CurrentUserService current;
    public UploadController(AvatarService avatars,CurrentUserService current) { this.avatars=avatars; this.current=current; }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String,String>>> upload(@RequestPart MultipartFile file,@RequestParam String usage) {
        String url=avatars.upload(current.requireCurrentUserId(),file,usage);
        return ResponseEntity.status(201).body(ApiResponse.ok(Map.of("url",url)));
    }
}
