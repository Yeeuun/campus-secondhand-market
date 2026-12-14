package com.campusmarket.common.config;

import com.campusmarket.common.BusinessException;
import com.campusmarket.common.security.ActorPort;
import com.campusmarket.m06review.service.OrderPort;
import com.campusmarket.m07report.service.TargetPort;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

/** Bind these ports to the owning modules' Java Services during team integration. */
@AutoConfiguration
@Profile("!demo & !d-test")
public class TeamServiceConfiguration {
    private static BusinessException missing(String code) {
        return new BusinessException(503,code,"尚未接入对应模块的业务服务");
    }
    @Bean @ConditionalOnMissingBean(ActorPort.class)
    ActorPort actors() { return new ActorPort() {
        public long requireUser(jakarta.servlet.http.HttpServletRequest request) { throw missing("AUTH_ADAPTER_REQUIRED"); }
        public void requireCsrf(jakarta.servlet.http.HttpServletRequest request) { throw missing("AUTH_ADAPTER_REQUIRED"); }
    }; }
    @Bean @ConditionalOnMissingBean(OrderPort.class)
    OrderPort orders() { return new OrderPort() {
        public com.campusmarket.m06review.dto.OrderSnapshot lock(long id) { throw missing("ORDER_ADAPTER_REQUIRED"); }
        public java.util.List<Long> overdueIds(java.time.LocalDateTime cutoff,long after,int limit) { throw missing("ORDER_ADAPTER_REQUIRED"); }
    }; }
    @Bean @ConditionalOnMissingBean(TargetPort.class)
    TargetPort targets() { return (actor,type,id,order)-> { throw missing("TARGET_ADAPTER_REQUIRED"); }; }
}
