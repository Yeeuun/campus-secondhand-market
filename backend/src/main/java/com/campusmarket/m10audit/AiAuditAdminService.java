package com.campusmarket.m10audit;

import com.campusmarket.m08admin.repository.AuditLogRepository;
import com.campusmarket.m08admin.service.AdminActorResolver;
import com.campusmarket.m08admin.service.AdminApiException;
import java.util.List;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AiAuditAdminService {
    private final AiAuditRepository records;
    private final AdminActorResolver actors;
    private final AuditLogRepository audit;

    AiAuditAdminService(AiAuditRepository records, AdminActorResolver actors, AuditLogRepository audit) {
        this.records = records;
        this.actors = actors;
        this.audit = audit;
    }

    List<AiAuditRecord> list() {
        actors.requireAdminId();
        try {
            return records.list();
        } catch (BadSqlGrammarException error) {
            var cause = error.getSQLException();
            if (cause != null && ("42S02".equals(cause.getSQLState()) || cause.getErrorCode() == 42104)) {
                throw new AdminApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_AUDIT_SCHEMA_MISSING",
                        "当前数据库缺少 AI 审核表。请执行 V011 数据库迁移后重试。");
            }
            throw error;
        }
    }

    List<AiAuditRecord> history(String targetType, long targetId) {
        actors.requireAdminId();
        if (targetId < 1 || (!"item".equals(targetType) && !"report".equals(targetType))) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "无效的审核对象");
        }
        return records.history(AiAuditIntake.Target.valueOf(targetType), targetId);
    }

    @Transactional
    public void reviewConversation(long id, String decision, String reason) {
        long actor = actors.requireAdminId();
        if (!"confirmed".equals(decision) && !"dismissed".equals(decision)
                || reason == null || reason.isBlank() || reason.strip().length() > 200) {
            throw new AdminApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "请提交有效的复核结论和理由");
        }
        if (!records.review(id, actor, decision)) {
            throw new AdminApiException(HttpStatus.CONFLICT, "AI_AUDIT_STATE_CONFLICT", "对话预警已复核或不存在");
        }
        audit.append(actor, "ai_audit", id, "confirmed".equals(decision)
                ? "AI_CONVERSATION_RISK_CONFIRMED" : "AI_CONVERSATION_RISK_DISMISSED", reason.strip());
    }
}
