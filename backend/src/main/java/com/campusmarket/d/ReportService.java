package com.campusmarket.d;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;

@Service
public class ReportService implements Ports.ReportQueue {
    private final JdbcTemplate jdbc;
    private final Ports.TargetPort targets;
    private final Clock clock;
    public ReportService(JdbcTemplate jdbc,Ports.TargetPort targets,Clock clock) {this.jdbc=jdbc;this.targets=targets;this.clock=clock;}
    private RowMapper<Domain.Report> mapper() { return (r,n)->new Domain.Report(r.getLong("id"),r.getLong("reporter_id"),r.getString("target_type"),r.getLong("target_id"),r.getObject("order_id",Long.class),r.getString("reason"),r.getString("description"),r.getString("status"),r.getString("resolution"),r.getTimestamp("created_at").toLocalDateTime(),r.getTimestamp("updated_at").toLocalDateTime()); }
    @Transactional
    public Domain.Report submit(long actor,Domain.ReportInput input) {
        long target=Validation.id(input.targetId());
        String type=input.targetType();
        if(type==null || !Set.of("item","user","order").contains(type)) throw BusinessException.invalid("举报对象为 item/user/order");
        if(input.orderId()!=null) Validation.id(input.orderId());
        if(input.reason()==null || !Set.of("false_information","prohibited_item","harassment","trade_dispute","other").contains(input.reason())) throw BusinessException.invalid("请选择有效举报原因");
        String description=Validation.text(input.description(),200);
        Long orderId="order".equals(type)?Long.valueOf(target):input.orderId();
        if("trade_dispute".equals(input.reason()) && orderId==null) throw BusinessException.invalid("交易纠纷需关联订单");
        targets.validate(actor,type,target,input.orderId());
        // Lock a stable row even when no report exists yet. Also works across application instances.
        jdbc.update("INSERT INTO report_guard(reporter_id,target_type,target_id) VALUES(?,?,?) ON DUPLICATE KEY UPDATE target_id=VALUES(target_id)",actor,type,target);
        jdbc.queryForList("SELECT reporter_id FROM report_guard WHERE reporter_id=? AND target_type=? AND target_id=? FOR UPDATE",actor,type,target);
        var now=LocalDateTime.now(clock);
        // MySQL REPEATABLE READ: use current read, not a snapshot established in target validation.
        var prior=jdbc.query("SELECT * FROM report WHERE reporter_id=? AND target_type=? AND target_id=? AND created_at>? ORDER BY created_at DESC,id DESC LIMIT 1 FOR UPDATE",mapper(),actor,type,target,now.minusHours(24));
        if(!prior.isEmpty()) return prior.get(0);
        jdbc.update("INSERT INTO report(reporter_id,target_type,target_id,order_id,reason,description,status,created_at,updated_at) VALUES(?,?,?,?,?,?,'pending',?,?)",actor,type,target,orderId,input.reason(),description,now,now);
        return jdbc.query("SELECT * FROM report WHERE reporter_id=? AND target_type=? AND target_id=? ORDER BY id DESC LIMIT 1",mapper(),actor,type,target).get(0);
    }
    public Domain.Page<Domain.Report> pending(String status,int page,int size) {
        int offset=Validation.offset(page,size);
        if(status==null || !Set.of("pending","processed","rejected").contains(status)) throw BusinessException.invalid("举报状态无效");
        return new Domain.Page<>(jdbc.query("SELECT * FROM report WHERE status=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",mapper(),status,size,offset),jdbc.queryForObject("SELECT COUNT(*) FROM report WHERE status=?",Long.class,status));
    }
    @Transactional
    public Domain.Report resolve(long id,String status,String resolution) {
        Validation.id(id);
        if(status==null || !Set.of("processed","rejected").contains(status)) throw BusinessException.invalid("处理结果无效");
        String text=Validation.text(resolution,500);
        if(text.isBlank()) throw BusinessException.invalid("请填写处理说明");
        if(jdbc.update("UPDATE report SET status=?,resolution=?,updated_at=? WHERE id=?",status,text,LocalDateTime.now(clock),id)==0) throw new BusinessException(404,"REPORT_NOT_FOUND","举报不存在");
        return jdbc.queryForObject("SELECT * FROM report WHERE id=?",mapper(),id);
    }
}
