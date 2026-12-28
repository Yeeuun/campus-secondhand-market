package com.campusmarket.m01auth;

import com.campusmarket.m01auth.config.M01Configuration;
import com.campusmarket.m01auth.mail.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class M01ConfigurationTest {
    private final ApplicationContextRunner runner=new ApplicationContextRunner().withUserConfiguration(M01Configuration.class)
            .withPropertyValues("m01.smtp.enabled=false", "m01.mock-mail-enabled=false", "m01.allowed-email-domains=mail.szpu.edu.cn",
                    "m01.verification-secret=unit-test-only-key-not-for-production-0000",
                    "campusmarket.upload-dir=target/config-test-uploads","m01.upload-dir=target/config-test-uploads",
                    "m01.mock-mailbox-dir=target/config-test-mailbox");
    @Test void defaultDeliveryNeverFallsBackToMock() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            var sender=context.getBean(MailSender.class);
            assertThat(sender).isNotInstanceOf(MockMailSender.class);
            assertThatThrownBy(() -> sender.sendVerificationCode("test@mail.szpu.edu.cn","123456")).isInstanceOf(MailDeliveryException.class);
        });
    }
    @Test void mockNeedsExplicitProfileAndFlag() {
        runner.withPropertyValues("m01.mock-mail-enabled=true").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("m01.mock-mail-enabled=true","spring.profiles.active=dev").run(context -> {
            assertThat(context).hasNotFailed(); assertThat(context.getBean(MailSender.class)).isInstanceOf(MockMailSender.class);
        });
    }
    @Test void productionMixedWithDevRefusesMock() {
        runner.withPropertyValues("m01.mock-mail-enabled=true","spring.profiles.active=prod,dev").run(context -> assertThat(context).hasFailed());
    }
    @Test void blankKeyAndDomainsRefuseStartup() {
        runner.withPropertyValues("m01.verification-secret=").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("m01.allowed-email-domains=").run(context -> assertThat(context).hasFailed());
    }
    @Test void mailboxCannotBeServedAsUploads() {
        runner.withPropertyValues("m01.mock-mail-enabled=true","spring.profiles.active=dev",
                "m01.mock-mailbox-dir=target/config-test-uploads/avatars/inbox").run(context -> assertThat(context).hasFailed());
    }
    @Test void smtpAndMockCannotBothBeEnabled() {
        runner.withPropertyValues("m01.smtp.enabled=true","m01.mock-mail-enabled=true")
                .run(context -> assertThat(context).hasFailed());
    }
    @Test void smtpWithoutCredentialsFailsClosed() {
        runner.withPropertyValues("m01.smtp.enabled=true","spring.mail.username=","spring.mail.password=")
                .run(context -> assertThat(context).hasFailed());
    }
}
