package com.campusmarket.m05message.service;

import java.text.Normalizer;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ContactPolicy {
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[-\\s]*)?1[3-9](?:[-\\s]*[0-9]){9}(?![0-9])");
    private static final Pattern LABEL = Pattern.compile("(?i)(?:微\\s*信|威信|薇信|wechat|weixin|(?<![a-z])wx|扣扣|q\\s*q|手机(?:号)?|电话|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}");
    private static final Pattern QQ = Pattern.compile("(?<![0-9.])[1-9][0-9]{6,11}(?![0-9.])");
    public String validate(String input) {
        if (input == null || input.isBlank() || input.codePointCount(0,input.length())>500)
            throw new M05Exception(400,"INVALID_INPUT","消息须为 1 至 500 字纯文本");
        String normalized=Normalizer.normalize(input,Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]", "");
        if (normalized.isBlank() || input.matches("(?s).*[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F].*"))
            throw new M05Exception(400,"INVALID_INPUT","消息不能为空或包含不可见控制字符");
        // Short bare numbers can be prices/models. Block 7–12 digit IDs only as whole messages.
        if (PHONE.matcher(normalized.replaceAll("[\\s-]", "")).find() || LABEL.matcher(normalized).find() || QQ.matcher(normalized.strip()).matches())
            throw new M05Exception(400,"CONTACT_BLOCKED","请在站内沟通，不要发送手机、QQ 或微信等联系方式");
        return input.strip();
    }
}
