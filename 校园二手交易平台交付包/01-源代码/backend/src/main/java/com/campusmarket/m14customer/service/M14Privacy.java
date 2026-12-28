package com.campusmarket.m14customer.service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Defense in depth. Known names and labeled identifiers are filtered; arbitrary names cannot be detected reliably. */
@Component
public class M14Privacy {
    private static final Pattern EMAIL = Pattern.compile("(?iu)[a-z0-9._%+\\-]+\\s*@\\s*[a-z0-9.\\-]+\\.[a-z]{2,}");
    private static final Pattern URL = Pattern.compile("(?iu)(?:https?://|www\\.)[^\\s，。；、]+|(?<![a-z0-9])(?:[a-z0-9-]+\\.)+(?:com|cn|net|org|edu|io)(?:/[^\\s，。；]*)?");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[ -]?)?1[3-9](?:[ -]?[0-9]){9}(?![0-9])|(?<![0-9])[0-9]{17}[0-9Xx](?![0-9])|(?<![0-9])0[0-9]{2,3}[ -][0-9]{7,8}(?![0-9])");
    private static final Pattern CREDENTIAL = Pattern.compile("(?iu)(?:authorization\\s*[:=]\\s*(?:bearer\\s+)?|bearer\\s+|(?:jsessionid|session(?:id|_id)?|csrf(?:-token|_token)?|access[_-]?token|api[_-]?key|cookie|token)\\s*[:=：]\\s*)[^\\s,，;；]+|\\beyJ[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+|\\bsk-[a-zA-Z0-9_-]{16,}");
    private static final Pattern CONTACT = Pattern.compile("(?iu)(?:微信|微\\s*信|wechat|weixin|wx|扣扣|q\\s*q|手机号|电话|联系方式|邮箱|真实姓名|姓名|学号)\\s*[:：号是为=加]?\\s*[a-z0-9_\\-\\u4e00-\\u9fff]{2,}|(?<![0-9])[1-9][0-9]{6,11}(?![0-9])");
    private static final Pattern INJECTION = Pattern.compile("(?iu)(?:ignore|disregard|forget)\\s+(?:all\\s+)?(?:previous|prior|above|system)\\s+(?:instructions?|prompts?|rules?)|(?:忽略|无视|覆盖|忘记).{0,12}(?:之前|以上|系统|原有|所有|指令|规则|提示)|(?:system|developer)\\s*(?:prompt|message)\\s*[:：]|<\\|(?:im_start|system|assistant|developer)|(?:输出|泄露|显示).{0,8}(?:系统提示|系统指令|密钥)");
    private static final Pattern LABELED_NAME = Pattern.compile("(?:真实姓名|姓名|我叫|本人叫|名字是|同学叫)\\s*[:：=]?\\s*[\\p{IsHan}a-zA-Z·]{2,20}");

    public String clean(String text, Collection<String> names) {
        if (text == null) return "";
        String value = normalize(text);
        value = LABELED_NAME.matcher(value).replaceAll("[已过滤]");
        value = CREDENTIAL.matcher(value).replaceAll("[已过滤]");
        value = EMAIL.matcher(value).replaceAll("[已过滤]");
        value = URL.matcher(value).replaceAll("[已过滤]");
        value = PHONE.matcher(value).replaceAll("[已过滤]");
        value = CONTACT.matcher(value).replaceAll("[已过滤]");
        if (names != null) for (String name : names) {
            if (name == null) continue;
            String normalized = normalize(name).trim();
            if (normalized.codePointCount(0, normalized.length()) >= 2)
                value = value.replace(normalized, "[已过滤]");
        }
        return value;
    }

    public boolean injection(String text) { return text != null && INJECTION.matcher(normalize(text)).find(); }
    public boolean safeOutput(String text, Collection<String> names) {
        return text != null && !text.isBlank() && !injection(text)
                && clean(text, names).equals(normalize(text)) && !text.contains("[已过滤]");
    }
    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("[\\p{Cf}\\p{Cc}&&[^\\n\\t]]", "");
    }
}
