package com.campusmarket.common;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class UploadRootTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RootConfiguration.class);

    @Test
    void honorsSharedUploadDirBeforeLegacyStandaloneProperty() {
        runner.withPropertyValues("UPLOAD_DIR=target/shared-uploads", "m02.upload-dir=target/legacy-uploads")
                .run(context -> assertThat(context.getBean(UploadRoot.class).path())
                        .isEqualTo(Path.of("target/shared-uploads").toAbsolutePath().normalize()));
    }

    @Test
    void keepsM02StandaloneUploadDirFallback() {
        runner.withPropertyValues("m02.upload-dir=target/legacy-uploads")
                .run(context -> assertThat(context.getBean(UploadRoot.class).path())
                        .isEqualTo(Path.of("target/legacy-uploads").toAbsolutePath().normalize()));
    }

    @Configuration(proxyBeanMethods = false)
    @Import(UploadRoot.class)
    static class RootConfiguration { }
}
