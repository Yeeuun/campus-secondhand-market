package com.campusmarket.m01auth;

import com.campusmarket.m01auth.entity.Account;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.campusmarket.m01auth.service.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.*;
import com.campusmarket.common.ApiResponse;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;

abstract class IdentityAcceptance {
    @TestConfiguration static class Support {
        @Bean TestAdminController testAdminController(CurrentUserService current) { return new TestAdminController(current); }
    }
    @RestController @RequestMapping("/api/v1/test-only-admin")
    static class TestAdminController {
        private final CurrentUserService current;
        TestAdminController(CurrentUserService current) { this.current=current; }
        @GetMapping ApiResponse<CurrentUserService.CurrentIdentity> check() { return ApiResponse.ok(current.requireAdmin()); }
    }
    @Autowired CurrentUserService current;
    @Autowired AccountStatusService statuses;
    @Autowired AccountRepository accounts;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    Account user,admin;
    void validateDatabase() throws Exception {}
    @BeforeEach void prepare() throws Exception {
        validateDatabase();
        user=accounts.create("identity-it-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now());
        admin=accounts.create("identity-it-"+UUID.randomUUID()+"@mail.szpu.edu.cn",Instant.now());
        jdbc.update("UPDATE `user` SET role='admin' WHERE id=?",admin.id());
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    UsernamePasswordAuthenticationToken token(Account account) {
        // Deliberately forge admin authority, demonstrating that DB identity is authoritative.
        return UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(account.id()),null,List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
    void as(Account account) { SecurityContextHolder.getContext().setAuthentication(token(account)); }
    void rejected(String code,Runnable operation) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(M01Exception.class,e->assertThat(e.code()).isEqualTo(code));
    }
    @Test void identityRequiresActiveAuthenticatedAccount() {
        SecurityContextHolder.clearContext(); rejected("SESSION_EXPIRED",current::requireCurrentIdentity);
        as(user); assertThat(current.requireCurrentIdentity()).isEqualTo(new CurrentUserService.CurrentIdentity(user.id(),"user","active"));
        rejected("FORBIDDEN",current::requireAdmin);
        as(admin); assertThat(current.requireAdmin()).isEqualTo(new CurrentUserService.CurrentIdentity(admin.id(),"admin","active"));
        jdbc.update("UPDATE `user` SET status='banned' WHERE id=?",admin.id());
        rejected("ACCOUNT_BANNED",current::requireAdmin);
    }
    @Test void revokedRoleIsRejectedWithSameAuthentication() {
        as(admin); var original=SecurityContextHolder.getContext().getAuthentication(); assertThat(current.requireAdmin().userId()).isEqualTo(admin.id());
        jdbc.update("UPDATE `user` SET role='user' WHERE id=?",admin.id());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(original);
        rejected("FORBIDDEN",current::requireAdmin); rejected("FORBIDDEN",()->statuses.setBanned(user.id(),true));
        assertThat(accounts.find(user.id()).orElseThrow().status()).isEqualTo("active");
    }
    @Test void globalHandlerProtectsOtherModuleController() throws Exception {
        mvc.perform(get("/api/v1/test-only-admin").with(authentication(token(user))))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/test-only-admin").with(authentication(token(admin))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("admin"));
        jdbc.update("UPDATE `user` SET role='user' WHERE id=?",admin.id());
        mvc.perform(get("/api/v1/test-only-admin").with(authentication(token(admin))))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void existingSessionLosesAdminAccessAfterRevocation() throws Exception {
        var session=new MockHttpSession();
        var context=SecurityContextHolder.createEmptyContext(); context.setAuthentication(token(admin));
        session.setAttribute("SPRING_SECURITY_CONTEXT",context);
        mvc.perform(get("/api/v1/test-only-admin").session(session)).andExpect(status().isOk());
        jdbc.update("UPDATE `user` SET role='user' WHERE id=?",admin.id());
        mvc.perform(get("/api/v1/test-only-admin").session(session))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/users/me").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("user"));
    }
    @Test void selfAndPublicHttpProfilesAndPatchBoundaries() throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
        mvc.perform(get("/api/v1/users/"+admin.id()+"/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").with(authentication(token(user))).param("userId",Long.toString(admin.id())).param("role","admin"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(user.id())).andExpect(jsonPath("$.data.role").value("user")).andExpect(jsonPath("$.data.status").value("active")).andExpect(jsonPath("$.data.email").doesNotExist());
        mvc.perform(get("/api/v1/users/me").with(authentication(token(admin))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("admin")).andExpect(jsonPath("$.data.status").value("active"));
        mvc.perform(get("/api/v1/users/"+admin.id()+"/profile").with(authentication(token(user))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.role").doesNotExist()).andExpect(jsonPath("$.data.user.status").doesNotExist()).andExpect(jsonPath("$.data.user.email").doesNotExist());
        mvc.perform(get("/api/v1/users/"+admin.id()+"/profile").with(authentication(token(user))))
            .andExpect(jsonPath("$.data.orders").doesNotExist()).andExpect(jsonPath("$.data.favorites").doesNotExist());
        for(String field:List.of("role","status","email","userId")) {
            mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf()).contentType("application/json").content("{\""+field+"\":\"admin\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(admin))).with(csrf()).contentType("application/json").content("{\"nickname\":\"synthetic admin\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("admin")).andExpect(jsonPath("$.data.status").value("active"));
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).contentType("application/json").content("{\"nickname\":\"x\"}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }
    @Test void bioIsPersistentPublicAndLimitedByUnicodeCodePoints() throws Exception {
        String text="😀".repeat(100);
        String payload=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.Map.of("bio",text));
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf()).contentType("application/json").content(payload))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").value(text));
        mvc.perform(get("/api/v1/users/me").with(authentication(token(user))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").value(text));
        mvc.perform(get("/api/v1/users/"+user.id()+"/profile").with(authentication(token(admin))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.bio").value(text));
        String tooLong=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.Map.of("bio",text+"a"));
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf()).contentType("application/json").content(tooLong))
            .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf()).contentType("application/json").content("{\"bio\":\"\"}"))
            .andExpect(status().isOk());
        assertThat(accounts.find(user.id()).orElseThrow().bio()).isNull();
    }
    @Test void bioReusesNormalizedHardContentRulesWithoutApplyingSoftWarnings() throws Exception {
        for(String bio:List.of("１ ３ ８ ０ ０ １ ３ ８ ０ ０ ０","h t t p s : / /example.com","傻 逼")) {
            String payload=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.Map.of("bio",bio));
            mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf())
                    .contentType("application/json").content(payload))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mvc.perform(patch("/api/v1/users/me").with(authentication(token(user))).with(csrf())
                .contentType("application/json").content("{\"bio\":\"欢迎私聊讨论商品\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").value("欢迎私聊讨论商品"));
    }
    @Test void expiredAndBannedAccountCannotObtainIdentity() {
        as(admin); jdbc.update("UPDATE `user` SET status='banned' WHERE id=?",admin.id());
        rejected("ACCOUNT_BANNED",current::requireCurrentIdentity);
        var missing=UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(Long.MAX_VALUE),null,List.of());
        SecurityContextHolder.getContext().setAuthentication(missing); rejected("SESSION_EXPIRED",current::requireCurrentIdentity);
    }
}
