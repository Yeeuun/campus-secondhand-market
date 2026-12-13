package com.campusmarket.m05message.service;

import java.text.Normalizer;
import java.util.regex.Pattern;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ContactPolicy {
    public record Rules(Map<String,List<String>> hardWords,List<String> softWords) {}
    public record Result(boolean hardBlocked,boolean softRisk) {}
    private final Rules rules;
    public ContactPolicy(ObjectMapper mapper) {
        try { rules=mapper.readValue(new ClassPathResource("m05-moderation.json").getInputStream(),Rules.class); }
        catch (java.io.IOException e) { throw new IllegalStateException("Missing moderation rules",e); }
    }
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86)?1[3-9][0-9]{9}(?![0-9])");
    private static final Pattern LINK = Pattern.compile("(?i)(?:https?://|www\\.|(?<![a-z0-9])(?:[a-z0-9-]+\\.)+(?:com|cn|net|org|edu|io)(?![a-z0-9]))");
    private static final Pattern LABEL = Pattern.compile("(?i)(?:微\\s*信|威信|薇信|wechat|weixin|(?<![a-z])wx|扣扣|q\\s*q|手机(?:号)?|电话|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}");
    private static final Pattern QQ = Pattern.compile("(?<![0-9.])[1-9][0-9]{6,11}(?![0-9.])");
    public Result assess(String input) {
        String normalized=Normalizer.normalize(input,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[\\p{Z}\\s\\p{Cf}]","");
        String compact=normalized.replaceAll("[-_·•]", "");
        boolean hard=PHONE.matcher(compact).find() || LINK.matcher(normalized).find() || LABEL.matcher(normalized).find() || QQ.matcher(normalized).matches()
            || rules.hardWords().values().stream().flatMap(List::stream).anyMatch(compact::contains);
        boolean soft=rules.softWords().stream().anyMatch(compact::contains);
        return new Result(hard,soft);
    }
    public String validate(String input) {
        if (input == null || input.isBlank() || input.codePointCount(0,input.length())>500)
            throw new M05Exception(400,"INVALID_INPUT","消息须为 1 至 500 字纯文本");
        String normalized=Normalizer.normalize(input,Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]", "");
        if (normalized.isBlank() || input.matches("(?s).*[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F].*"))
            throw new M05Exception(400,"INVALID_INPUT","消息不能为空或包含不可见控制字符");
        if (assess(input).hardBlocked())
            throw new M05Exception(400,"CONTACT_BLOCKED","消息包含违规内容或外部联系方式");
        return input;
    }
}
