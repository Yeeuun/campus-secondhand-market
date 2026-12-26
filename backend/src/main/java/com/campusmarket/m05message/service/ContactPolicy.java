package com.campusmarket.m05message.service;

import com.campusmarket.common.ContentRiskPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.text.Normalizer;

@Component
public class ContactPolicy {
    public record Result(boolean hardBlocked, boolean softRisk) {}
    private final ContentRiskPolicy contentRisk;

    @Autowired public ContactPolicy(ContentRiskPolicy contentRisk) { this.contentRisk = contentRisk; }

    /** Retained for existing focused tests and simple consumers. */
    public ContactPolicy(ObjectMapper mapper) { this(new ContentRiskPolicy(mapper)); }

    public Result assess(String input) {
        ContentRiskPolicy.Result result = contentRisk.assess(input);
        return new Result(result.hardBlocked(), result.softRisk());
    }

    public String validate(String input) {
        if (input == null || input.isBlank() || input.codePointCount(0, input.length()) > 500)
            throw new M05Exception(400, "INVALID_INPUT", "消息须为 1 至 500 字纯文本");
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]", "");
        if (normalized.isBlank() || input.matches("(?s).*[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F].*"))
            throw new M05Exception(400, "INVALID_INPUT", "消息不能为空或包含不可见控制字符");
        if (assess(input).hardBlocked())
            throw new M05Exception(400, "CONTACT_BLOCKED", "消息包含违规内容或外部联系方式");
        return input;
    }
}
