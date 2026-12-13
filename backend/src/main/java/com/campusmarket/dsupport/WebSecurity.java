package com.campusmarket.dsupport;

import com.campusmarket.d.*;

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
public class WebSecurity {
    @Bean @ConditionalOnMissingBean(Ports.ActorPort.class)
    Ports.ActorPort actorPort(JdbcTemplate jdbc,@Value("${d.session-user-key:userId}") String userKey,@Value("${d.csrf-session-key:csrfToken}") String csrfKey) {
        return new Ports.ActorPort() {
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
    @Bean
    OncePerRequestFilter dSecurityFilter(Ports.ActorPort actors,ObjectMapper json) {
        return new OncePerRequestFilter() {
            protected boolean shouldNotFilter(HttpServletRequest req) {
                String path=req.getRequestURI().substring(req.getContextPath().length());
                return !(path.equals("/api/v1/reviews") || path.startsWith("/api/v1/reviews/") || path.equals("/api/v1/reports") || path.equals("/api/v1/uploads") || path.startsWith("/uploads/"));
            }
            protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws IOException,ServletException {
                try {
                    actors.requireUser(req);
                    if(!Set.of("GET","HEAD","OPTIONS").contains(req.getMethod())) actors.requireCsrf(req);
                    chain.doFilter(req,res);
                } catch(BusinessException e) {
                    res.setStatus(e.status);res.setContentType("application/json;charset=UTF-8");
                    json.writeValue(res.getWriter(),new Domain.Envelope<>(e.code,e.getMessage(),null));
                }
            }
        };
    }
}
