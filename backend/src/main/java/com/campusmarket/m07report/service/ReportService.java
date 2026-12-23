package com.campusmarket.m07report.service;

import com.campusmarket.integration.abcd.support.BusinessException;
import com.campusmarket.integration.abcd.support.Validation;
import com.campusmarket.integration.abcd.support.Page;
import com.campusmarket.m07report.entity.Report;
import com.campusmarket.m07report.dto.ReportInput;
import com.campusmarket.m10audit.AiAuditIntake;
import com.campusmarket.m09credit.service.ReportCreditRule;

import com.campusmarket.m07report.repository.JdbcReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.List;

@Service
public class ReportService implements ReportQueue {
    private final JdbcReportRepository repository;
    private final TargetPort targets;
    private final Clock clock;
    private final AiAuditIntake audit;
    public ReportService(JdbcReportRepository repository,TargetPort targets,Clock clock,AiAuditIntake audit) {this.repository=repository;this.targets=targets;this.clock=clock.withZone(java.time.ZoneId.of("Asia/Shanghai"));this.audit=audit;}
    public record Submission(Report report, boolean duplicate) {}
    @Transactional
    public Report submit(long actor,ReportInput input) { return submitResult(actor,input).report(); }
    @Transactional
    public Submission submitResult(long actor,ReportInput input) {
        long target=Validation.id(input.targetId());
        String type=input.targetType();
        if(type==null || !Set.of("item","user","order").contains(type)) throw BusinessException.invalid("举报对象为 item/user/order");
        if(input.orderId()!=null) Validation.id(input.orderId());
        ReportCreditRule.of(input.reason());
        String description=Validation.text(input.description(),200);
        Long orderId="order".equals(type)?Long.valueOf(target):input.orderId();
        if(Set.of("trade_dispute", "no_show").contains(input.reason()) && orderId==null) throw BusinessException.invalid("交易纠纷或恶意爽约需关联订单");
        targets.validate(actor,type,target,input.orderId());
        repository.lockTarget(actor,type,target);
        var now=LocalDateTime.now(clock);
        var prior=repository.recent(actor,type,target,now.minusHours(24));
        if(prior!=null) return new Submission(prior,true);
        var report=repository.insert(actor,type,target,orderId,input.reason(),description,now);
        audit.submit(AiAuditIntake.Target.report,report.id(),"report-submit-"+report.id(),
                ReportAuditRedactor.reportText(type,input.reason(),description),List.of());
        return new Submission(report,false);
    }
    public Page<Report> pending(String status,int page,int size) {
        int offset=Validation.offset(page,size);
        if(status==null || !Set.of("pending","processed","rejected").contains(status)) throw BusinessException.invalid("举报状态无效");
        return repository.list(status,size,offset);
    }
    public java.util.List<Report> all() { return repository.findAll(); }
    public Report find(long id) { return repository.findById(id); }
    public Report lock(long id) { return repository.lockById(Validation.id(id)); }
    @Transactional
    public Report resolve(long id,String status,String resolution) {
        Validation.id(id);
        if(status==null || !Set.of("processed","rejected").contains(status)) throw BusinessException.invalid("处理结果无效");
        String text=Validation.text(resolution,500);
        if(text.isBlank()) throw BusinessException.invalid("请填写处理说明");
        return repository.resolve(id,status,text,LocalDateTime.now(clock));
    }
}
