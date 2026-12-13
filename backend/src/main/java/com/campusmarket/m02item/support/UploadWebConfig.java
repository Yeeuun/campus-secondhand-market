package com.campusmarket.m02item.support;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * 商品图片的静态访问与上传体积配置。
 * 团队 application.yml 未配置 spring.servlet.multipart，这里提供 MultipartConfigElement 满足
 * “单张 5MB、单次请求 60MB”的上传要求；若后续团队统一在 yml 中配置，可删除本 Bean。
 */
@Configuration
public class UploadWebConfig implements WebMvcConfigurer {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final long MAX_REQUEST_SIZE = 60L * 1024 * 1024;

    @Value("${m02.upload-dir:./uploads}")
    private String uploadDir;

    /** 数据库保存相对 URL（/uploads/...），此处映射到独立上传目录。 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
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
