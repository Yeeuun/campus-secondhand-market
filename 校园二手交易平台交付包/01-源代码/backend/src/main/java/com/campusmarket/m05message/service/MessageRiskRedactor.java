package com.campusmarket.m05message.service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Comparator;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Removes known identifiers before any context leaves the message module. */
@Component
public class MessageRiskRedactor {
    private static final Pattern CREDENTIAL = Pattern.compile(
            "(?i)(?:authorization\\s*[:=]\\s*(?:bearer\\s+)?|(?:password|passwd|pwd|token|session(?:id)?|cookie|密码|验证码|登录凭证)\\s*[:：=是为]\\s*)[^\\s,，;；]+");
    private static final Pattern HEADER = Pattern.compile("(?im)(?:authorization|cookie|set-cookie)\\s*[:=][^\\r\\n]*");
    private static final Pattern INTRO_NAME = Pattern.compile("(?:我叫|真实姓名[是为：:]?|姓名[是为：:]?|名字[是为：:]?)[\\s：:]*[\\p{IsHan}]{2,4}");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+\\s*@\\s*[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[ -]?)?1(?:[ -]?[0-9]){10}(?![0-9])");
    private static final Pattern CONTACT = Pattern.compile(
            "(?i)(?:微信|威信|薇信|wechat|weixin|wx|扣扣|qq|电话|手机|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}|https?://[^\\s，。；]+|www\\.[^\\s，。；]+");

    public String redact(String input, Collection<String> knownNames) {
        String value = Normalizer.normalize(input, Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]", "");
        value = HEADER.matcher(value).replaceAll("[凭证已脱敏]");
        value = CREDENTIAL.matcher(value).replaceAll("[凭证已脱敏]");
        value = INTRO_NAME.matcher(value).replaceAll("[姓名已脱敏]");
        value = EMAIL.matcher(value).replaceAll("[邮箱已脱敏]");
        value = PHONE.matcher(value).replaceAll("[电话已脱敏]");
        value = CONTACT.matcher(value).replaceAll("[联系方式已脱敏]");
        for (String name : knownNames.stream().filter(n -> n != null && !n.isBlank())
                .sorted(Comparator.comparingInt(String::length).reversed()).toList()) {
            value = value.replace(Normalizer.normalize(name, Normalizer.Form.NFKC), "[姓名已脱敏]");
        }
        return value;
    }
}
