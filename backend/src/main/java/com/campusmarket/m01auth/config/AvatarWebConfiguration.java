package com.campusmarket.m01auth.config;

import com.campusmarket.m01auth.service.AvatarService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class AvatarWebConfiguration implements WebMvcConfigurer {
    private final AvatarService avatars;
    public AvatarWebConfiguration(AvatarService avatars) { this.avatars=avatars; }
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Only the avatar subtree; other modules retain ownership of their upload paths.
        registry.addResourceHandler("/uploads/avatars/**").addResourceLocations(avatars.root().resolve("avatars").toUri().toString()+"/");
    }
}
