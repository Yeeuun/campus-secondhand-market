package com.campusmarket.m01auth;

import com.campusmarket.common.UploadRoot;
import com.campusmarket.m01auth.config.*;
import com.campusmarket.m01auth.mail.*;
import com.campusmarket.m01auth.service.*;
import com.fasterxml.jackson.databind.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.*;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = H2OnlyTestDatabaseGuard.class)
@Import({M01IntegrationTest.Support.class, M01IsolatedAdapters.class})
class M01IntegrationTest {
    @TestConfiguration static class Support {
        @Bean @Primary MutableClock testClock() { return new MutableClock(); }
        @Bean @Primary RecordingMail testMail() { return new RecordingMail(); }
        // M01's isolated schema has no D upload_record table; retain B's real disk and image checks.
        @Bean("reviewUploadStorage") @Primary com.campusmarket.common.UploadStorage testUploadStorage(
                com.campusmarket.m02item.service.UploadService storage) { return storage::store; }
    }
    static class MutableClock extends Clock {
        private volatile Instant now=Instant.parse("2026-12-12T12:00:00Z");
        void reset() { now=Instant.parse("2026-12-12T12:00:00Z"); }
        void advance(long seconds) { now=now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
    static class RecordingMail implements MailSender {
        final Map<String,String> inbox=new ConcurrentHashMap<>();
        volatile boolean fail;
        @Override public void sendVerificationCode(String email,String code) {
            if(fail) throw new MailDeliveryException("simulated secret error",null);
            inbox.put(email,code);
        }
    }
    @Autowired AuthService auth;
    @Autowired CurrentUserService current;
    @Autowired AccountStatusService statuses;
    @Autowired CampusEmailPolicy policy;
    @Autowired MutableClock clock;
    @Autowired RecordingMail mail;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired SessionRegistry registry;
    @Autowired UploadRoot uploadRoot;
    @Autowired AvatarService avatars;
    @Autowired jakarta.servlet.MultipartConfigElement multipartConfig;
    @Autowired ApplicationContext applicationContext;
    final String email="demo-student-01@mail.szpu.edu.cn";
    @BeforeEach void reset() {
        jdbc.update("DELETE FROM email_verification_code"); jdbc.update("DELETE FROM `user`");
        registry.getAllPrincipals().forEach(p -> registry.getAllSessions(p,true).forEach(s -> registry.removeSessionInformation(s.getSessionId())));
        clock.reset(); mail.inbox.clear(); mail.fail=false; SecurityContextHolder.clearContext();
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void exactDomainAndEmailSyntax() {
        assertThat(policy.allows(email)).isTrue();
        assertThat(policy.allows("Student@MAIL.SZPU.EDU.CN")).isTrue();
        for(String value:List.of("a@evilmail.szpu.edu.cn","a@mail.szpu.edu.cn.evil.com","a@sub.mail.szpu.edu.cn","a@@mail.szpu.edu.cn"," a@mail.szpu.edu.cn","A <a@mail.szpu.edu.cn>","a..b@mail.szpu.edu.cn")) assertThat(policy.allows(value)).isFalse();
        assertThat(policy.allows(null)).isFalse();
        assertThatThrownBy(() -> new CampusEmailPolicy("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CampusEmailPolicy("mail.szpu.edu.cn,")).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void secureDeliveryAndCooldownBoundary() {
        auth.sendCode(email); String code=mail.inbox.get(email);
        assertThat(code).matches("[0-9]{6}");
        assertThat(jdbc.queryForObject("SELECT code_digest FROM email_verification_code",String.class)).hasSize(64).isNotEqualTo(code);
        clock.advance(59); expect("CODE_COOLDOWN",() -> auth.sendCode(email));
        clock.advance(1); auth.sendCode(email);
    }
    @Test void expirationBoundary() {
        auth.sendCode(email); clock.advance(600);
        expect("CODE_EXPIRED",() -> auth.login(email,mail.inbox.get(email)));
    }
    @Test void codeValidJustBeforeExpiry() {
        auth.sendCode(email); clock.advance(599); assertThat(auth.login(email,mail.inbox.get(email)).id()).isPositive();
    }
    @Test void fiveErrorsPersistAndInvalidate() {
        auth.sendCode(email); String correct=mail.inbox.get(email); String wrong=correct.equals("000000")?"000001":"000000";
        for(int i=1;i<=5;i++) expect(i==5?"CODE_ATTEMPTS_EXCEEDED":"CODE_INVALID",() -> auth.login(email,wrong));
        assertThat(jdbc.queryForObject("SELECT failures FROM email_verification_code",Integer.class)).isEqualTo(5);
        expect("CODE_ATTEMPTS_EXCEEDED",() -> auth.login(email,correct));
    }
    @Test void firstRegistrationReuseAndOneTimeConsumption() {
        auth.sendCode(email); String code=mail.inbox.get(email); var first=auth.login(email,code);
        assertThat(first.nickname()).isEqualTo("20260001"); assertThat(first.role()).isEqualTo("user");
        expect("CODE_INVALID",() -> auth.login(email,code));
        clock.advance(60); auth.sendCode(email); var again=auth.login(email,mail.inbox.get(email));
        assertThat(again.id()).isEqualTo(first.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user`",Integer.class)).isEqualTo(1);
    }
    @Test void deliveryFailureRollsBackAndReturns503() throws Exception {
        mail.fail=true;
        mvc.perform(post("/api/v1/auth/code").with(csrf()).contentType("application/json").content("{\"email\":\""+email+"\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("MAIL_UNAVAILABLE"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("simulated secret"))));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_verification_code",Integer.class)).isZero();
        mail.fail=false; auth.sendCode(email);
    }
    @Test void concurrentSendHasOneWinner() throws Exception {
        List<String> results=concurrent(() -> { try { auth.sendCode(email); return "OK"; } catch(M01Exception e) { return e.code(); } });
        assertThat(results).containsExactlyInAnyOrder("OK","CODE_COOLDOWN");
    }
    @Test void concurrentConsumeHasOneWinner() throws Exception {
        auth.sendCode(email); String code=mail.inbox.get(email);
        List<String> results=concurrent(() -> { try { auth.login(email,code); return "OK"; } catch(M01Exception e) { return e.code(); } });
        assertThat(results).containsExactlyInAnyOrder("OK","CODE_INVALID");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM `user`",Integer.class)).isEqualTo(1);
    }
    @Test void concurrentWrongAttemptsNeverExceedFive() throws Exception {
        auth.sendCode(email); String wrong=mail.inbox.get(email).equals("000000")?"000001":"000000";
        for(int i=0;i<4;i++) { try { auth.login(email,wrong); } catch(M01Exception ignored) { } }
        assertThat(concurrent(() -> { try { auth.login(email,wrong); return "OK"; } catch(M01Exception e) { return e.code(); } }))
                .containsOnly("CODE_ATTEMPTS_EXCEEDED");
        assertThat(jdbc.queryForObject("SELECT failures FROM email_verification_code",Integer.class)).isEqualTo(5);
    }
    @Test void sessionRotationCsrfAndLogout() throws Exception {
        MvcResult initial=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session=(MockHttpSession)initial.getRequest().getSession(); String oldId=session.getId();
        String token=json.readTree(initial.getResponse().getContentAsString()).at("/data/token").asText();
        mvc.perform(post("/api/v1/auth/code").session(session).contentType("application/json").content("{\"email\":\""+email+"\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post("/api/v1/auth/code").session(session).header("X-CSRF-TOKEN",token).contentType("application/json").content("{\"email\":\""+email+"\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.code").doesNotExist());
        mvc.perform(post("/api/v1/auth/login").session(session).header("X-CSRF-TOKEN",token).contentType("application/json").content(loginJson()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("user"))
                .andExpect(jsonPath("$.data.status").value("active"));
        assertThat(session.getId()).isNotEqualTo(oldId);
        mvc.perform(get("/api/v1/users/me").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN",token)).andExpect(status().isForbidden());
        String fresh=json.readTree(mvc.perform(get("/api/v1/auth/csrf").session(session)).andReturn().getResponse().getContentAsString()).at("/data/token").asText();
        mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN",fresh)).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    }
    @Test void anonymousProfileIs401() throws Exception { mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized()); }
    @Test void patchWhitelistAndPublicPrivacy() throws Exception {
        MockHttpSession session=loggedIn();
        mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content("{\"nickname\":\"新昵称\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("新昵称"));
        for(String field:List.of("role","status","email","userId")) mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content("{\""+field+"\":\"admin\"}"))
                .andExpect(status().isBadRequest());
        long id=jdbc.queryForObject("SELECT id FROM `user`",Long.class);
        mvc.perform(get("/api/v1/users/"+id+"/profile").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.nickname").value("新昵称")).andExpect(jsonPath("$.data.user.email").doesNotExist())
                .andExpect(jsonPath("$.data.user.role").doesNotExist()).andExpect(jsonPath("$.data.onSale.status").value("NOT_INTEGRATED"));
    }
    @Test void avatarUploadOwnershipAndStaticRead() throws Exception {
        MockHttpSession session=loggedIn();
        ByteArrayOutputStream data=new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"png",data);
        var file=new MockMultipartFile("file","avatar.png","image/png",data.toByteArray());
        mvc.perform(multipart("/api/v1/uploads").file(file).param("usage","avatar").session(session))
                .andExpect(status().isForbidden());
        String body=mvc.perform(multipart("/api/v1/uploads").file(file).param("usage","avatar").session(session).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String url=json.readTree(body).at("/data/url").asText();
        mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("avatarUrl",url))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.avatarUrl").value(url));
        mvc.perform(get(url).session(session)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        for(String usage:List.of("item","review")) {
            String otherBody=mvc.perform(multipart("/api/v1/uploads").file(file).param("usage",usage).session(session).with(csrf()))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.usage").value(usage))
                    .andReturn().getResponse().getContentAsString();
            String otherUrl=json.readTree(otherBody).at("/data/url").asText();
            assertThat(otherUrl).startsWith("/uploads/");
            assertThat(java.nio.file.Files.isRegularFile(uploadRoot.path().resolve(otherUrl.substring("/uploads/".length())))).isTrue();
            mvc.perform(get(otherUrl).session(session)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
            mvc.perform(get(otherUrl)).andExpect(status().isUnauthorized());
        }
        var tooLargeItem=new MockMultipartFile("file","large.png","image/png",new byte[5*1024*1024+1]);
        mvc.perform(multipart("/api/v1/uploads").file(tooLargeItem).param("usage","item").session(session).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
        var tooLargeAvatar=new MockMultipartFile("file","large.png","image/png",new byte[(int)AvatarService.MAX_BYTES+1]);
        mvc.perform(multipart("/api/v1/uploads").file(tooLargeAvatar).param("usage","avatar").session(session).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(patch("/api/v1/users/me").session(session).with(csrf()).contentType("application/json").content("{\"avatarUrl\":\"/uploads/avatars/999/no.png\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/uploads").file(new MockMultipartFile("file","x.png","image/png",new byte[]{1,2,3})).param("usage","avatar").session(session).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
    }
    @Test void uploadWritersAndSingleProtectedHandlerShareRootAndLimits() {
        assertThat(avatars.root()).isEqualTo(uploadRoot.path());
        assertThat(multipartConfig.getMaxFileSize()).isEqualTo(5L*1024*1024);
        assertThat(multipartConfig.getMaxRequestSize()).isEqualTo(60L*1024*1024);
        long uploadMappings=applicationContext.getBeansOfType(SimpleUrlHandlerMapping.class).values().stream()
                .flatMap(mapping -> mapping.getUrlMap().keySet().stream())
                .filter("/uploads/**"::equals).count();
        assertThat(uploadMappings).isEqualTo(1);
        long uploadControllers=applicationContext.getBeansOfType(org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class)
                .values().stream().flatMap(mapping -> mapping.getHandlerMethods().keySet().stream())
                .filter(info -> info.getPatternValues().contains("/api/v1/uploads")).count();
        assertThat(uploadControllers).isEqualTo(1);
    }
    @Test void banExpiresAllSessionsAndBlocksLogin() throws Exception {
        MockHttpSession first=loggedIn(); long id=jdbc.queryForObject("SELECT id FROM `user`",Long.class);
        clock.advance(60); MockHttpSession second=loggedIn();
        jdbc.update("INSERT INTO `user` (email,nickname,role,status,registered_at,updated_at) VALUES ('admin-test@mail.szpu.edu.cn','Admin','admin','active',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        long admin=jdbc.queryForObject("SELECT id FROM `user` WHERE role='admin'",Long.class);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(admin),null,List.of()));
        statuses.setBanned(id,true); SecurityContextHolder.clearContext();
        assertThat(registry.getAllSessions(new CurrentUserService.Principal(id),true)).hasSize(2).allMatch(s -> s.isExpired());
        mvc.perform(get("/api/v1/users/me").session(first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").session(second)).andExpect(status().isUnauthorized());
        clock.advance(60); auth.sendCode(email); expect("ACCOUNT_BANNED",() -> auth.login(email,mail.inbox.get(email)));
    }
    @Test void normalUserCannotBan() {
        auth.sendCode(email); var user=auth.login(email,mail.inbox.get(email));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(user.id()),null,List.of()));
        expect("FORBIDDEN",() -> statuses.setBanned(user.id(),true));
    }
    @Test void mockEnvironmentGuard() {
        M01Configuration.requireMockEnvironment("dev"); M01Configuration.requireMockEnvironment("test");
        assertThatThrownBy(() -> M01Configuration.requireMockEnvironment()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> M01Configuration.requireMockEnvironment("dev","prod")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> M01Configuration.requireMockEnvironment("test","production")).isInstanceOf(IllegalStateException.class);
    }
    private MockHttpSession loggedIn() throws Exception {
        auth.sendCode(email);
        return (MockHttpSession)mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType("application/json").content(loginJson()))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }
    private String loginJson() throws Exception { return json.writeValueAsString(Map.of("email",email,"code",mail.inbox.get(email))); }
    private void expect(String code,Runnable action) { assertThatThrownBy(action::run).isInstanceOfSatisfying(M01Exception.class,e -> assertThat(e.code()).isEqualTo(code)); }
    private List<String> concurrent(Callable<String> action) throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        Callable<String> work=() -> { ready.countDown(); if(!start.await(5,TimeUnit.SECONDS)) throw new IllegalStateException("barrier timeout"); return action.call(); };
        try { var first=pool.submit(work); var second=pool.submit(work); assertThat(ready.await(5,TimeUnit.SECONDS)).isTrue(); start.countDown();
            return List.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }
}
