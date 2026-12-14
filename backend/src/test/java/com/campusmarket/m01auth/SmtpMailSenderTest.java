package com.campusmarket.m01auth;

import com.campusmarket.m01auth.mail.SmtpMailSender;
import com.campusmarket.m01auth.service.CodeSourceLimiter;
import com.campusmarket.m01auth.service.M01Exception;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:smtp;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "m01.smtp.enabled=true","m01.mock-mail-enabled=false","m01.smtp.from=sender@example.invalid",
        "spring.mail.username=sender@example.invalid","spring.mail.password=synthetic-test-only"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers=H2OnlyTestDatabaseGuard.class)
class SmtpMailSenderTest {
    @MockitoBean JavaMailSender transport;
    @Autowired com.campusmarket.m01auth.mail.MailSender sender;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Test void deliversOnlyPlainTextCodeWithExpectedSubject() throws Exception {
        assertThat(sender).isInstanceOf(SmtpMailSender.class);
        String email="smtp-"+UUID.randomUUID()+"@mail.szpu.edu.cn";
        mvc.perform(post("/api/v1/auth/code").with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("email",email))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.code").doesNotExist());
        var captured=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(transport).send(captured.capture());
        SimpleMailMessage message=captured.getValue();
        assertThat(message.getTo()).containsExactly(email);
        assertThat(message.getFrom()).isEqualTo("sender@example.invalid");
        assertThat(message.getSubject()).isEqualTo("【校园集市】登录验证码");
        assertThat(message.getText()).matches("你好！\\n\\n你正在登录校园集市，你的登录验证码为：[0-9]{6}。\\n\\n验证码10分钟内有效，请勿向他人泄露。\\n\\n如非本人操作，请忽略本邮件。\\n\\n校园集市");
    }
    @Test void authenticationFailureIs503AndIssuanceRollsBack() throws Exception {
        String email="smtp-fail-"+UUID.randomUUID()+"@mail.szpu.edu.cn";
        doThrow(new MailAuthenticationException("synthetic-private-detail")).when(transport).send(any(SimpleMailMessage.class));
        mvc.perform(post("/api/v1/auth/code").with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("email",email))))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("MAIL_UNAVAILABLE"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("synthetic-private-detail"))));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_verification_code WHERE email=?",Integer.class,email)).isZero();
        verify(transport).send(any(SimpleMailMessage.class));
    }
    @Test void nonCampusRecipientNeverReachesSmtp() throws Exception {
        mvc.perform(post("/api/v1/auth/code").with(csrf()).contentType("application/json").content("{\"email\":\"someone@example.invalid\"}"))
                .andExpect(status().isBadRequest());
        assertThatThrownBy(() -> sender.sendVerificationCode("someone@example.invalid","123456")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(transport);
    }
    @Test void sourceLimitIsIndependentAndResetsAtBoundary() {
        var clock=new M01IntegrationTest.MutableClock();
        var limiter=new CodeSourceLimiter(clock,2);
        limiter.acquire("source-a"); limiter.acquire("source-a");
        assertThatThrownBy(() -> limiter.acquire("source-a")).isInstanceOfSatisfying(M01Exception.class,e -> assertThat(e.code()).isEqualTo("CODE_SOURCE_LIMIT"));
        limiter.acquire("source-b"); clock.advance(599);
        assertThatThrownBy(() -> limiter.acquire("source-a")).isInstanceOf(M01Exception.class);
        clock.advance(1); limiter.acquire("source-a");
    }
    @Test void concurrentSourceRequestsDoNotExceedQuota() throws Exception {
        var limiter=new CodeSourceLimiter(new M01IntegrationTest.MutableClock(),2);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(6);
        try {
            var tasks=new ArrayList<java.util.concurrent.Callable<Boolean>>();
            for(int i=0;i<12;i++) tasks.add(() -> { try { limiter.acquire("shared"); return true; } catch(M01Exception e) { return false; } });
            int allowed=0;
            for(var result:pool.invokeAll(tasks)) if(result.get()) allowed++;
            assertThat(allowed).isEqualTo(2);
        } finally { pool.shutdownNow(); }
    }
}
