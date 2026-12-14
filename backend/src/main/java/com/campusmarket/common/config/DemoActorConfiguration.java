package com.campusmarket.common.config;

import com.campusmarket.common.BusinessException;
import com.campusmarket.common.ApiResponse;
import com.campusmarket.common.security.ActorPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
@AutoConfiguration
@org.springframework.context.annotation.Profile({"demo","d-test"})
public class DemoActorConfiguration {
    @Bean
    org.springframework.security.web.SecurityFilterChain fixtureSecurity(org.springframework.security.config.annotation.web.builders.HttpSecurity http) throws Exception {
        // Fixture routes use the D session/CSRF filter below instead of A's production login.
        return http.csrf(c -> c.disable()).authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }
    @Bean @ConditionalOnMissingBean(ActorPort.class)
    ActorPort actorPort(JdbcTemplate jdbc,@Value("${d.session-user-key:userId}") String userKey,@Value("${d.csrf-session-key:csrfToken}") String csrfKey) {
        return new ActorPort() {
            public long requireUser(HttpServletRequest request) {
                var session=request.getSession(false);
                var raw=session==null?null:session.getAttribute(userKey);
                long id=raw instanceof Number n?n.longValue():-1;
                if(id<=0 || jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE id=? AND status='active'",Integer.class,id)!=1)
                    throw new BusinessException(401,"SESSION_EXPIRED","请先登录，或登录已失效");
                return id;
            }
            public void requireCsrf(HttpServletRequest request) {
                var session=request.getSession(false);
                var expected=session==null?null:session.getAttribute(csrfKey);
                var actual=request.getHeader("X-CSRF-TOKEN");
                if(!(expected instanceof String token) || token.isBlank() || actual==null || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),actual.getBytes(StandardCharsets.UTF_8)))
                    throw new BusinessException(403,"CSRF_INVALID","页面凭据失效，请刷新后重试");
            }
        };
    }
}
