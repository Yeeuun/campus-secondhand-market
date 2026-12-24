package com.campusmarket.integration.m09fixture;

import com.campusmarket.common.ApiResponse;
import com.campusmarket.integration.abcd.DExceptionHandler;
import com.campusmarket.integration.abcd.support.*;
import com.campusmarket.m06review.service.ImagePort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.*;

@Configuration
@Profile("m09-isolated-test")
@EnableAutoConfiguration(exclude={SecurityAutoConfiguration.class,UserDetailsServiceAutoConfiguration.class})
@ComponentScan(basePackages={"com.campusmarket.m06review","com.campusmarket.m07report","com.campusmarket.m09credit"})
@Import({DemoJdbcAdapters.class,DemoActorConfiguration.class,FixtureCreditConfiguration.class,DExceptionHandler.class})
public class M09TestConfiguration {
    // M10 is outside this isolated credit fixture; its real handoff is covered by M07ReportAuditAcceptanceTest.
    @Bean com.campusmarket.m10audit.AiAuditIntake auditIntake() {
        return org.mockito.Mockito.mock(com.campusmarket.m10audit.AiAuditIntake.class);
    }
    @Bean Clock clock() { return Clock.system(ZoneId.of("Asia/Shanghai")); }
    @Bean ImagePort images() { return (user,urls)->{}; }
    @Bean OncePerRequestFilter fixtureSecurity(ActorPort actors,ObjectMapper json) {
        return new OncePerRequestFilter() {
            protected boolean shouldNotFilter(HttpServletRequest request) { return request.getRequestURI().matches("/api/v1/users/[0-9]+/credit"); }
            protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws IOException,ServletException {
                try {
                    actors.requireUser(req);
                    if(!java.util.Set.of("GET","HEAD","OPTIONS").contains(req.getMethod())) {
                        var session=req.getSession(false); Object token=session==null?null:session.getAttribute("csrfToken");
                        if(!(token instanceof String) || !token.equals(req.getHeader("X-CSRF-TOKEN"))) throw new BusinessException(403,"CSRF_INVALID","页面凭据失效");
                    }
                    chain.doFilter(req,res);
                } catch(BusinessException e) {
                    res.setStatus(e.status);res.setContentType("application/json;charset=UTF-8");
                    json.writeValue(res.getWriter(),ApiResponse.error(e.code,e.getMessage()));
                }
            }
        };
    }
}
