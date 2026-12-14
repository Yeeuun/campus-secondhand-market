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
public class WebSecurity {
    @Bean
    OncePerRequestFilter dSecurityFilter(ActorPort actors,ObjectMapper json) {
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
                    json.writeValue(res.getWriter(),new ApiResponse<>(e.code,e.getMessage(),null));
                }
            }
        };
    }
}
