package com.campusmarket.m02item.support;

import com.campusmarket.common.UploadRoot;
import jakarta.servlet.MultipartConfigElement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Shared upload static resource mapping and multipart limits for ABC and M02 standalone.
 */
@Configuration
public class UploadWebConfig implements WebMvcConfigurer {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final long MAX_REQUEST_SIZE = 60L * 1024 * 1024;

    private final UploadRoot uploadRoot;

    public UploadWebConfig(UploadRoot uploadRoot) {
        this.uploadRoot = uploadRoot;
    }

    /** All generated /uploads/... URLs resolve under the same root used by AvatarService and UploadService. */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = uploadRoot.path().toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**").addResourceLocations(location);
    }

    @Bean
    public MultipartConfigElement multipartConfigElement() {
        return new MultipartConfigElement(System.getProperty("java.io.tmpdir"),
                MAX_FILE_SIZE, MAX_REQUEST_SIZE, 0);
    }
}
