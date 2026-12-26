package com.campusmarket.m01auth;

import com.campusmarket.m01auth.config.M01Properties;
import com.campusmarket.m01auth.mail.CampusEmailPolicy;
import com.campusmarket.m01auth.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** Explicit opt-in: real MySQL, existing migration, unique synthetic records; never clears tables. */
@EnabledIfEnvironmentVariable(named="M01_MYSQL_ACCEPTANCE", matches="true")
@SpringBootTest(properties={"spring.sql.init.mode=never", "m01.mock-mail-enabled=true", "m01.smtp.enabled=false", "m01.code-source-limit=10000",
        "m01.mock-mailbox-dir=./target/mysql-acceptance-mailbox", "campusmarket.upload-dir=./target/mysql-acceptance-uploads"})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(M01MySqlAcceptanceTest.Support.class)
class M01MySqlAcceptanceTest {
    @TestConfiguration static class Support {
        @Bean @Primary AcceptanceClock acceptanceClock() { return new AcceptanceClock(); }
    }
    static final class AcceptanceClock extends Clock {
        private volatile Instant now=Instant.parse("2026-12-13T01:00:00Z");
        void reset() { now=Instant.parse("2026-12-13T01:00:00Z"); }
        void advance(long seconds) { now=now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
    @Autowired AuthService auth;
    @Autowired CampusEmailPolicy policy;
    @Autowired AccountStatusService statuses;
    @Autowired AcceptanceClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource source;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired M01Properties properties;
    @Autowired SessionRegistry registry;
    String email;

    @BeforeEach void isolatedRecord() throws Exception {
        try (var connection=source.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("MySQL");
            assertThat(connection.getCatalog()).isEqualTo("campus_market");
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:mysql://127.0.0.1:3306/campus_market");
        }
        email=newEmail(); clock.reset(); SecurityContextHolder.clearContext();
    }
    @AfterEach void clearThreadIdentity() { SecurityContextHolder.clearContext(); }

    @Test void realMySqlSchemaAndBigintPrimaryKey() {
        assertThat(jdbc.queryForObject("SELECT DATA_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='user' AND COLUMN_NAME='id'",String.class)).isEqualTo("bigint");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('user','email_verification_code')",Integer.class)).isEqualTo(2);
    }
    @Test void domainAdmissionRejectsNonCampusEmail() throws Exception {
        assertThat(policy.allows(email)).isTrue();
        mvc.perform(post("/api/v1/auth/code").with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("email","synthetic@example.invalid"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_NOT_ALLOWED"));
    }
    @Test void mockDeliveryAndProtectedDigestAreReal() throws Exception {
        String code=send(email);
        assertThat(code).matches("[0-9]{6}");
        String digest=jdbc.queryForObject("SELECT code_digest FROM email_verification_code WHERE email=?",String.class,email);
        String bare=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        assertThat(digest).hasSize(64).isNotEqualTo(bare).isNotEqualTo(code);
    }
    @Test void cooldownIsEnforcedAtSixtySeconds() throws Exception {
        send(email); clock.advance(59); expect("CODE_COOLDOWN",() -> auth.sendCode(email));
        clock.advance(1); send(email);
    }
    @Test void fiveWrongAttemptsCommitAndDisableCode() throws Exception {
        String correct=send(email), wrong=correct.equals("000000")?"000001":"000000";
        for(int attempt=1;attempt<=5;attempt++) expect(attempt==5?"CODE_ATTEMPTS_EXCEEDED":"CODE_INVALID",() -> auth.login(email,wrong));
        assertThat(jdbc.queryForObject("SELECT failures FROM email_verification_code WHERE email=?",Integer.class,email)).isEqualTo(5);
        expect("CODE_ATTEMPTS_EXCEEDED",() -> auth.login(email,correct));
    }
    @Test void controllableClockChecksBothExpiryBoundaries() throws Exception {
        String code=send(email); clock.advance(599); assertThat(auth.login(email,code).id()).isPositive();
        String other=newEmail(), expired=send(other); clock.advance(600);
        expect("CODE_EXPIRED",() -> auth.login(other,expired));
    }
    @Test void registrationPersistsAndExistingAccountIsReused() throws Exception {
        var first=auth.login(email,send(email));
        assertThat(jdbc.queryForObject("SELECT id FROM `user` WHERE email=?",Long.class,email)).isEqualTo(first.id());
        assertThat(first.nickname()).isEqualTo(email.substring(0,email.indexOf('@')));
        clock.advance(60); var second=auth.login(email,send(email));
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE email=?",Integer.class,email)).isEqualTo(1);
    }
    @Test void consumedCodeCannotBeReused() throws Exception {
        String code=send(email); auth.login(email,code); expect("CODE_INVALID",() -> auth.login(email,code));
        assertThat(jdbc.queryForObject("SELECT consumed FROM email_verification_code WHERE email=?",Boolean.class,email)).isTrue();
    }
    @Test void concurrentIssuanceHasOneWinner() throws Exception {
        assertThat(concurrent(() -> { try { auth.sendCode(email); return "OK"; } catch(M01Exception e) { return e.code(); } }))
                .containsExactlyInAnyOrder("OK","CODE_COOLDOWN");
    }
    @Test void concurrentConsumptionHasOneWinner() throws Exception {
        String code=send(email);
        assertThat(concurrent(() -> { try { auth.login(email,code); return "OK"; } catch(M01Exception e) { return e.code(); } }))
                .containsExactlyInAnyOrder("OK","CODE_INVALID");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE email=?",Integer.class,email)).isEqualTo(1);
    }
    @Test void concurrentWrongAttemptsCannotExceedLimit() throws Exception {
        String correct=send(email), wrong=correct.equals("000000")?"000001":"000000";
        for(int i=0;i<4;i++) expect("CODE_INVALID",() -> auth.login(email,wrong));
        assertThat(concurrent(() -> { try { auth.login(email,wrong); return "OK"; } catch(M01Exception e) { return e.code(); } }))
                .containsOnly("CODE_ATTEMPTS_EXCEEDED");
        assertThat(jdbc.queryForObject("SELECT failures FROM email_verification_code WHERE email=?",Integer.class,email)).isEqualTo(5);
    }
    @Test void sessionRotationCsrfAndLogout() throws Exception {
        var initial=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session=(MockHttpSession)initial.getRequest().getSession(); String before=session.getId();
        String token=json.readTree(initial.getResponse().getContentAsString()).at("/data/token").asText();
        String code=send(email);
        mvc.perform(post("/api/v1/auth/login").session(session).contentType("application/json").content(loginBody(email,code))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/login").session(session).header("X-CSRF-TOKEN",token).contentType("application/json").content(loginBody(email,code))).andExpect(status().isOk());
        assertThat(session.getId()).isNotEqualTo(before);
        mvc.perform(get("/api/v1/users/me").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN",token)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout").session(session).with(csrf())).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    }
    @Test void nicknamePatchPersistsAndSensitiveFieldsAreRejected() throws Exception {
        var session=loginSession(email);
        mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content("{\"nickname\":\"MySQL验收同学\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("MySQL验收同学"));
        assertThat(jdbc.queryForObject("SELECT nickname FROM `user` WHERE email=?",String.class,email)).isEqualTo("MySQL验收同学");
        for(String field:List.of("role","status","email")) mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of(field,"forbidden"))))
                .andExpect(status().isBadRequest());
    }
    @Test void avatarUploadPersistsOwnedPathAndCanBeRead() throws Exception {
        var session=loginSession(email);
        var bytes=new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(3,3,BufferedImage.TYPE_INT_RGB),"png",bytes);
        var result=mvc.perform(multipart("/api/v1/uploads").file(new MockMultipartFile("file","synthetic.png","image/png",bytes.toByteArray())).param("usage","avatar").session(session).with(csrf()))
                .andExpect(status().isCreated()).andReturn();
        String url=json.readTree(result.getResponse().getContentAsString()).at("/data/url").asText();
        mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("avatarUrl",url)))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT avatar_url FROM `user` WHERE email=?",String.class,email)).isEqualTo(url);
        mvc.perform(get(url).session(session)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
    }
    @Test void publicProfileDoesNotLeakEmailOrCredentials() throws Exception {
        var session=loginSession(email);
        long id=jdbc.queryForObject("SELECT id FROM `user` WHERE email=?",Long.class,email);
        mvc.perform(get("/api/v1/users/"+id+"/profile").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").doesNotExist()).andExpect(jsonPath("$.data.user.role").doesNotExist())
                .andExpect(jsonPath("$.data.user.status").doesNotExist()).andExpect(jsonPath("$.data.onSale.status").value("NOT_INTEGRATED"));
    }
    @Test void banningInvalidatesBothSessionsAndPreventsLogin() throws Exception {
        var first=loginSession(email); clock.advance(60); var second=loginSession(email);
        long id=jdbc.queryForObject("SELECT id FROM `user` WHERE email=?",Long.class,email);
        String adminEmail=newEmail(); var admin=auth.login(adminEmail,send(adminEmail));
        jdbc.update("UPDATE `user` SET role='admin' WHERE id=?",admin.id()); // Only the newly created synthetic admin.
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(admin.id()),null,List.of()));
        statuses.setBanned(id,true); SecurityContextHolder.clearContext();
        assertThat(registry.getAllSessions(new CurrentUserService.Principal(id),true)).hasSize(2).allMatch(s -> s.isExpired());
        mvc.perform(get("/api/v1/users/me").session(first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").session(second)).andExpect(status().isUnauthorized());
        clock.advance(60); String next=send(email); expect("ACCOUNT_BANNED",() -> auth.login(email,next));
        assertThat(jdbc.queryForObject("SELECT status FROM `user` WHERE id=?",String.class,id)).isEqualTo("banned");
    }
    @Test void databaseEnforcesUniqueEmailAndStatusConstraints() throws Exception {
        var user=auth.login(email,send(email));
        assertThatThrownBy(() -> jdbc.update("INSERT INTO `user` (email,nickname,role,status,registered_at,updated_at) VALUES (?,'duplicate','user','active',NOW(),NOW())",email)).isInstanceOf(DataIntegrityViolationException.class);
        // MySQL reports CHECK violations as HY000/3819; Spring may leave them uncategorized.
        assertThatThrownBy(() -> jdbc.update("UPDATE `user` SET status='invalid' WHERE id=?",user.id()))
                .isInstanceOfSatisfying(DataAccessException.class, failure ->
                        assertThat(((SQLException)failure.getMostSpecificCause()).getErrorCode()).isEqualTo(3819));
        assertThat(jdbc.queryForObject("SELECT status FROM `user` WHERE id=?",String.class,user.id())).isEqualTo("active");
    }

    private String newEmail() { return "m01-it-"+UUID.randomUUID()+"@mail.szpu.edu.cn"; }
    private String send(String recipient) throws Exception {
        auth.sendCode(recipient);
        String file=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(recipient.getBytes(StandardCharsets.UTF_8)))+".txt";
        return Files.readAllLines(Path.of(properties.mockMailboxDir()).resolve(file)).stream().filter(line -> line.startsWith("Code: ")).findFirst().orElseThrow().substring(6);
    }
    private MockHttpSession loginSession(String recipient) throws Exception {
        String code=send(recipient);
        return (MockHttpSession)mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType("application/json").content(loginBody(recipient,code)))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }
    private String loginBody(String recipient,String code) throws Exception { return json.writeValueAsString(Map.of("email",recipient,"code",code)); }
    private void expect(String code,Runnable action) { assertThatThrownBy(action::run).isInstanceOfSatisfying(M01Exception.class,e -> assertThat(e.code()).isEqualTo(code)); }
    private List<String> concurrent(Callable<String> task) throws Exception {
        var pool=Executors.newFixedThreadPool(2); var ready=new CountDownLatch(2); var start=new CountDownLatch(1);
        Callable<String> action=() -> { ready.countDown(); if(!start.await(5,TimeUnit.SECONDS)) throw new IllegalStateException("barrier timeout"); return task.call(); };
        try { var a=pool.submit(action); var b=pool.submit(action); assertThat(ready.await(5,TimeUnit.SECONDS)).isTrue(); start.countDown(); return List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS)); }
        finally { pool.shutdownNow(); }
    }
}
