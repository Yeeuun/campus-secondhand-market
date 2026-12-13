package com.campusmarket.m01auth.controller;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.dto.Profile;
import com.campusmarket.m01auth.service.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    public record CodeRequest(@NotBlank @Size(max=254) String email) { }
    public record LoginRequest(@NotBlank @Size(max=254) String email,@NotNull @Pattern(regexp="[0-9]{6}") String code) { }
    private final AuthService auth;
    private final SessionAuthenticationStrategy strategy;
    private final SecurityContextRepository contexts;
    private final CurrentUserService current;
    private final SessionRegistry registry;
    private final CodeSourceLimiter sourceLimiter;
    public AuthController(AuthService auth,SessionAuthenticationStrategy strategy,SecurityContextRepository contexts,CurrentUserService current,SessionRegistry registry,CodeSourceLimiter sourceLimiter) {
        this.auth=auth; this.strategy=strategy; this.contexts=contexts; this.current=current; this.registry=registry;
        this.sourceLimiter=sourceLimiter;
    }
    @GetMapping("/csrf") public ApiResponse<Map<String,String>> csrf(CsrfToken token) {
        return ApiResponse.ok(Map.of("headerName",token.getHeaderName(),"token",token.getToken()));
    }
    @PostMapping("/code") public ApiResponse<Map<String,Integer>> code(@Valid @RequestBody CodeRequest request,HttpServletRequest httpRequest) {
        sourceLimiter.acquire(httpRequest.getRemoteAddr());
        auth.sendCode(request.email()); return ApiResponse.ok(Map.of("expiresIn",600,"retryAfter",60));
    }
    @PostMapping("/login") public ApiResponse<Profile> login(@Valid @RequestBody LoginRequest body,HttpServletRequest request,HttpServletResponse response) {
        var account=auth.login(body.email(),body.code());
        var authentication=UsernamePasswordAuthenticationToken.authenticated(new CurrentUserService.Principal(account.id()),null,
                List.of(new SimpleGrantedAuthority("ROLE_"+account.role().toUpperCase(Locale.ROOT))));
        String oldId=request.getSession().getId();
        strategy.onAuthentication(authentication,request,response);
        registry.removeSessionInformation(oldId);
        // A ban racing with login cannot leave a usable authenticated context.
        current.requireActive(account.id());
        var context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication); SecurityContextHolder.setContext(context);
        contexts.saveContext(context,request,response);
        return ApiResponse.ok(Profile.from(account));
    }
    @PostMapping("/logout") public ApiResponse<Void> logout(HttpServletRequest request,HttpServletResponse response) {
        current.requireCurrentUser();
        var session=request.getSession(false);
        if(session!=null) registry.removeSessionInformation(session.getId());
        new SecurityContextLogoutHandler().logout(request,response,SecurityContextHolder.getContext().getAuthentication());
        return ApiResponse.ok(null);
    }
}
