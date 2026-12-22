package com.campusmarket.m07report.service;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * 举报送审前的最小化脱敏：只保留审核所需的举报类型、原因与描述片段，
 * 剔除邮箱、手机号、站外联系方式、链接与登录凭证。
 */
final class ReportAuditRedactor {

    /** 限制送审文本长度，避免把整段内容无限外送。 */
    private static final int MAX_TEXT = 1200;

    private static final Pattern CREDENTIAL = Pattern.compile(
            "(?i)(?:authorization\\s*[:=]\\s*(?:bearer\\s+)?|(?:password|passwd|pwd|token|session(?:id)?|cookie|密码|验证码|登录凭证)\\s*[:：=是为]\\s*)[^\\s,，;；]+");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+\\s*@\\s*[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[ -]?)?1(?:[ -]?[0-9]){10}(?![0-9])");
    private static final Pattern CONTACT = Pattern.compile(
            "(?i)(?:微信|威信|薇信|wechat|weixin|wx|扣扣|qq|电话|手机|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}|https?://[^\\s，。；]+|www\\.[^\\s，。；]+");

    private ReportAuditRedactor() {
    }

    /** 把举报类型、原因与描述拼成送审文本，脱敏后截断到固定上限。 */
    static String reportText(String type, String reason, String description) {
        String raw = "targetType=" + type + "\nreason=" + reason + "\n" + (description == null ? "" : description.trim());
        String value = Normalizer.normalize(raw, Normalizer.Form.NFKC).replaceAll("[\\p{Cf}]", "");
        value = CREDENTIAL.matcher(value).replaceAll("[凭证已脱敏]");
        value = EMAIL.matcher(value).replaceAll("[邮箱已脱敏]");
        value = PHONE.matcher(value).replaceAll("[电话已脱敏]");
        value = CONTACT.matcher(value).replaceAll("[联系方式已脱敏]");
        value = value.trim();
        return value.length() <= MAX_TEXT ? value : value.substring(0, MAX_TEXT);
    }
}
