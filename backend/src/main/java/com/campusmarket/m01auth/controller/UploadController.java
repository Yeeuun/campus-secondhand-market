package com.campusmarket.m01auth.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.*;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.ObjectProvider;
import com.campusmarket.common.UploadStorage;
import org.springframework.context.annotation.Profile;

@RestController
@RequestMapping("/api/v1/uploads")
@Profile("!m02-standalone")
public class UploadController {
    private final AvatarService avatars;
    private final CurrentUserService current;
    private final UploadRecords records;
    private final ObjectProvider<UploadStorage> otherUploads;
    public UploadController(AvatarService avatars,CurrentUserService current,ObjectProvider<UploadStorage> otherUploads,UploadRecords records) {
        this.avatars=avatars; this.current=current; this.otherUploads=otherUploads; this.records=records;
    }
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String,String>>> upload(@RequestPart MultipartFile file,@RequestParam String usage) {
        long owner=current.requireCurrentUserId();
        String url;
        if ("avatar".equals(usage)) {
            url=avatars.upload(current.requireCurrentUserId(),file,usage);
        } else if ("item".equals(usage) || "review".equals(usage)) {
            UploadStorage storage=otherUploads.getIfAvailable();
            if (storage==null) throw new M01Exception(503,"UPLOAD_UNAVAILABLE","对应图片上传服务尚未接入");
            url=storage.store(file,usage);
            records.record(owner,usage,url);
        } else {
            throw M01Exception.invalid("usage 仅支持 avatar / item / review");
        }
        return ResponseEntity.status(201).body(ApiResponse.ok(Map.of("url",url,"usage",usage)));
    }
}
