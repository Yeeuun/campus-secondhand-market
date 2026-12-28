package com.campusmarket.common;

import org.springframework.web.multipart.MultipartFile;

/** Shared upload boundary; modules keep ownership of usage-specific validation and metadata. */
public interface UploadStorage {
    String store(MultipartFile file, String usage);
}
