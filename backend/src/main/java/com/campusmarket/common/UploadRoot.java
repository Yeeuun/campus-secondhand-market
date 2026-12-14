package com.campusmarket.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/** One canonical storage root shared by upload writers and the protected static resource handler. */
@Component
public final class UploadRoot {
    private final Path path;

    public UploadRoot(@Value("${campusmarket.upload-dir:${UPLOAD_DIR:${m02.upload-dir:./uploads}}}") String configuredPath) {
        this.path = Path.of(configuredPath).toAbsolutePath().normalize();
    }

    public Path path() {
        return path;
    }
}
