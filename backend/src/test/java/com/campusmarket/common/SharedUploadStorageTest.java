package com.campusmarket.common;

import com.campusmarket.m01auth.service.AvatarService;
import com.campusmarket.m01auth.service.M01Exception;
import com.campusmarket.m02item.service.UploadService;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m02item.support.UploadWebConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;
import jakarta.servlet.MultipartConfigElement;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharedUploadStorageTest {
    @TempDir Path temporaryRoot;

    @Test
    void avatarItemAndReviewUseTheSameRootAndResolvableUrls() throws Exception {
        UploadRoot root = new UploadRoot(temporaryRoot.toString());
        AvatarService avatars = new AvatarService(root);
        UploadService uploads = new UploadService(root, "jpg,png");
        byte[] png = validPng();

        String avatarUrl = avatars.upload(41L, image(png), "avatar");
        assertStoredAtUrl(root, avatarUrl);
        for (String usage : new String[]{"item", "review"}) {
            String url = uploads.store(image(png), usage);
            assertStoredAtUrl(root, url);
            assertThat(url).startsWith("/uploads/" + YearMonth.now().format(DateTimeFormatter.ofPattern("yyyyMM")) + "/");
        }
    }

    @Test
    void keepsAvatarTwoMiBAndSharedUploadFiveMiBLimits() throws Exception {
        UploadRoot root = new UploadRoot(temporaryRoot.toString());
        AvatarService avatars = new AvatarService(root);
        UploadService uploads = new UploadService(root, "jpg,png");
        MockMultipartFile tooLargeAvatar = image(new byte[(int) AvatarService.MAX_BYTES + 1]);
        MockMultipartFile tooLargeSharedImage = image(new byte[5 * 1024 * 1024 + 1]);

        assertThatThrownBy(() -> avatars.upload(41L, tooLargeAvatar, "avatar"))
                .isInstanceOfSatisfying(M01Exception.class, e -> assertThat(e.code()).isEqualTo("INVALID_INPUT"));
        assertThatThrownBy(() -> uploads.store(tooLargeSharedImage, "item"))
                .isInstanceOfSatisfying(com.campusmarket.m02item.support.BizException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_IMAGE));
    }

    @Test
    void oneUploadsPatternMapsToTheCanonicalRoot() throws Exception {
        UploadRoot root = new UploadRoot(temporaryRoot.toString());
        StaticApplicationContext applicationContext = new StaticApplicationContext();
        ExposedResourceHandlerRegistry registry = new ExposedResourceHandlerRegistry(applicationContext, new MockServletContext());

        new UploadWebConfig(root).addResourceHandlers(registry);

        SimpleUrlHandlerMapping mapping = registry.mapping();
        assertThat(mapping.getUrlMap()).containsOnlyKeys("/uploads/**");
        ResourceHttpRequestHandler handler = (ResourceHttpRequestHandler) mapping.getUrlMap().get("/uploads/**");
        assertThat(handler.getLocations()).hasSize(1);
        assertThat(handler.getLocations().get(0).getURI()).isEqualTo(root.path().toUri());

        MultipartConfigElement multipart = new UploadWebConfig(root).multipartConfigElement();
        assertThat(multipart.getMaxFileSize()).isEqualTo(5L * 1024 * 1024);
        assertThat(multipart.getMaxRequestSize()).isEqualTo(60L * 1024 * 1024);
    }

    private static void assertStoredAtUrl(UploadRoot root, String url) {
        assertThat(url).startsWith("/uploads/");
        String relativePath = url.substring("/uploads/".length());
        assertThat(Files.isRegularFile(root.path().resolve(relativePath))).isTrue();
    }

    private static MockMultipartFile image(byte[] content) {
        return new MockMultipartFile("file", "image.png", "image/png", content);
    }

    private static byte[] validPng() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", output);
        return output.toByteArray();
    }

    private static final class ExposedResourceHandlerRegistry extends ResourceHandlerRegistry {
        private ExposedResourceHandlerRegistry(StaticApplicationContext context, MockServletContext servletContext) {
            super(context, servletContext);
        }

        private SimpleUrlHandlerMapping mapping() {
            return (SimpleUrlHandlerMapping) super.getHandlerMapping();
        }
    }
}
