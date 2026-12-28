package com.campusmarket.m10audit;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "m10.model.provider", havingValue = "local", matchIfMissing = true)
class LocalAuditModel implements AuditModel {

    private final String mode;

    LocalAuditModel(@Value("${m10.local-model.mode:success}") String mode) {
        if (!List.of("success", "failure", "timeout").contains(mode)) {
            throw new IllegalArgumentException("m10.local-model.mode must be success, failure or timeout");
        }
        this.mode = mode;
    }

    @Override public Result inspect(AiAuditIntake.Target target, String text, List<String> images) throws InterruptedException {
        if ("failure".equals(mode)) throw new IllegalStateException("模拟模型调用失败");
        if ("timeout".equals(mode)) Thread.sleep(10_000);
        return switch (target) {
            case item -> new Result("low", "", "本地模拟：商品图文低风险，请核对原内容。", "approve_item");
            case report -> new Result("medium", "举报证据待核实", "本地模拟：请核对举报与关联证据。", "review_report");
            case conversation -> new Result("high", "疑似站外引流", "本地模拟：请核实命中风控的会话片段。", "review_conversation");
        };
    }
}
