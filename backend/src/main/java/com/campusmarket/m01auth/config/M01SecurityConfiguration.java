package com.campusmarket.m01auth.config;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.m01auth.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.*;
import org.springframework.dao.DataAccessException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.core.session.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.*;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.session.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class M01SecurityConfiguration {
    /** Disable Boot's generated password account; email codes are the only login method. */
    @Bean public UserDetailsService emailOnlyUsers() {
        return username -> { throw new UsernameNotFoundException("Password login is not supported"); };
    }
    @Bean public SessionRegistry sessionRegistry() { return new SessionRegistryImpl(); }
    @Bean public HttpSessionEventPublisher httpSessionEventPublisher() { return new HttpSessionEventPublisher(); }
    @Bean public SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }
    @Bean public CsrfTokenRepository csrfTokenRepository() { return new HttpSessionCsrfTokenRepository(); }
    @Bean public SessionAuthenticationStrategy m01LoginStrategy(SessionRegistry registry,CsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrf),new RegisterSessionAuthenticationStrategy(registry)));
    }
    @Bean public SecurityFilterChain m01Security(HttpSecurity http, SessionRegistry registry,
            SecurityContextRepository contexts, CsrfTokenRepository csrf,CurrentUserService current,ObjectMapper mapper) throws Exception {
        http.securityMatcher("/api/**","/uploads/**")
                .csrf(c -> c.csrfTokenRepository(csrf))
                .securityContext(c -> c.securityContextRepository(contexts).requireExplicitSave(true))
                .formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable).requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a.requestMatchers("/api/v1/health","/api/v1/auth/csrf","/api/v1/auth/code","/api/v1/auth/login").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> write(mapper,res,401,"SESSION_EXPIRED","请先登录"))
                        .accessDeniedHandler((req,res,ex) -> write(mapper,res,403,ex instanceof CsrfException?"CSRF_INVALID":"FORBIDDEN","请求被拒绝，请检查权限或刷新 CSRF 令牌")))
                .sessionManagement(s -> s.maximumSessions(-1).sessionRegistry(registry)
                        .expiredSessionStrategy(event -> write(mapper,event.getResponse(),401,"SESSION_EXPIRED","会话已失效")));
        http.addFilterAfter(new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
                var auth=SecurityContextHolder.getContext().getAuthentication();
                if (auth!=null && auth.getPrincipal() instanceof CurrentUserService.Principal principal) {
                    try { current.requireActive(principal.userId()); }
                    catch (M01Exception failure) {
                        HttpSession session=request.getSession(false);
                        if(session!=null) session.invalidate();
                        SecurityContextHolder.clearContext();
                        write(mapper,response,failure.status(),failure.code(),failure.getMessage()); return;
                    } catch (DataAccessException failure) {
                        write(mapper,response,503,"DATABASE_UNAVAILABLE","数据服务暂不可用"); return;
                    }
                }
                chain.doFilter(request,response);
            }
        },ConcurrentSessionFilter.class);
        return http.build();
    }
    private static void write(ObjectMapper mapper,HttpServletResponse response,int status,String code,String message) throws IOException {
        response.setStatus(status); response.setContentType("application/json"); response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getWriter(),ApiResponse.error(code,message));
    }
}
