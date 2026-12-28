package com.campusmarket.integration.abcd;

import com.campusmarket.common.UploadStorage;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m02item.service.UploadService;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** A's existing upload controller selects this decorator; B retains disk/format validation. */
@Primary
@Component
public class ReviewUploadStorage implements UploadStorage {
    private final UploadService storage;
    private final UploadRecords records;
    private final CurrentUserService current;
    public ReviewUploadStorage(UploadService storage,UploadRecords records,CurrentUserService current) {
        this.storage=storage; this.records=records; this.current=current;
    }
    @Override public String store(MultipartFile file,String usage) {
        long owner=current.requireCurrentUserId();
        String url=storage.store(file,usage);
        if ("review".equals(usage)) records.record(owner,usage,url);
        return url;
    }
}
