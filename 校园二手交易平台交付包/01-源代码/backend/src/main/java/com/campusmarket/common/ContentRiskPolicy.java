package com.campusmarket.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Shared hard-content assessment used by profile and message input validation. */
@Component
public class ContentRiskPolicy {
    public record Rules(Map<String, List<String>> hardWords, List<String> softWords,
                        Map<String, List<String>> hardPatterns, Map<String, List<String>> softPatterns) {}
    public record Result(boolean hardBlocked, boolean softRisk) {}

    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86)?1[3-9][0-9]{9}(?![0-9])");
    private static final Pattern LINK = Pattern.compile("(?i)(?:https?://|www\\.|(?<![a-z0-9])(?:[a-z0-9-]+\\.)+(?:com|cn|net|org|edu|io)(?![a-z0-9]))");
    private static final Pattern LABEL = Pattern.compile("(?i)(?:微\\s*信|威信|薇信|wechat|weixin|(?<![a-z])wx|扣扣|q\\s*q|手机(?:号)?|电话|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}");
    private static final Pattern QQ = Pattern.compile("(?<![0-9.])[1-9][0-9]{6,11}(?![0-9.])");
    private final Rules rules;
    private final List<Pattern> hardPatterns;
    private final List<Pattern> softPatterns;

    public ContentRiskPolicy(ObjectMapper mapper) {
        try {
            rules = mapper.readValue(new ClassPathResource("content-risk-rules.json").getInputStream(), Rules.class);
            hardPatterns = compile(rules.hardPatterns());
            softPatterns = compile(rules.softPatterns());
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Missing content moderation rules", exception);
        }
    }

    private static List<Pattern> compile(Map<String, List<String>> groups) {
        return groups.values().stream().flatMap(List::stream).map(Pattern::compile).toList();
    }

    public Result assess(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[\\p{Z}\\s\\p{Cf}]", "");
        String compact = normalized.replaceAll("[-_·•]", "");
        boolean hard = PHONE.matcher(compact).find() || LINK.matcher(normalized).find()
                || LABEL.matcher(normalized).find() || QQ.matcher(normalized).matches()
                || rules.hardWords().values().stream().flatMap(List::stream).anyMatch(compact::contains)
                || hardPatterns.stream().anyMatch(pattern -> pattern.matcher(compact).find());
        boolean soft = rules.softWords().stream().anyMatch(compact::contains)
                || softPatterns.stream().anyMatch(pattern -> pattern.matcher(compact).find());
        return new Result(hard, soft);
    }
}
