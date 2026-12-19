package com.campusmarket.m09credit.config;
import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m09credit.service.CreditGovernancePort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;
import java.time.LocalDateTime;
@Configuration @Profile("!m09-isolated-test")
public class CreditConfiguration {
 @Bean @ConditionalOnMissingBean(CreditGovernancePort.class)
 CreditGovernancePort pendingGovernance(CurrentUserService current) {
  return new CreditGovernancePort() {
   public long requireAdmin(HttpServletRequest request) { return current.requireAdmin().userId(); }
   private BusinessException missing() { return new BusinessException(503,"CREDIT_GOVERNANCE_REQUIRED","尚未接入管理员信誉审计与处罚裁决服务"); }
   public void auditReviewHidden(long admin,long review,String reason,LocalDateTime now) { throw missing(); }
   public ConfirmedPenalty lockConfirmedPenalty(long report) { throw missing(); }
  };
 }
}
