package com.campusmarket.m14customer.service;

import com.campusmarket.m14customer.dto.CustomerDtos.*;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Validate model output against server-owned context. Never expose raw model responses on failure. */
@Component
public class ModelOutput {
    private static final Pattern YES = Pattern.compile("(?iu)确认|同意|可以|好的|没问题|就这样|成交|确定|\\bok\\b");
    private static final Pattern NO = Pattern.compile("不|没同意|未确认|别|拒绝|不行|不同意|not\\b");
    private final ObjectMapper json;
    private final M14Privacy privacy;
    public ModelOutput(ObjectMapper json, M14Privacy privacy) { this.json = json; this.privacy = privacy; }

    public JsonNode parse(String text) {
        if (text == null || text.length() > 16000) throw new IllegalArgumentException();
        try {
            var node = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(text);
            if (node == null || !node.isObject()) throw new IllegalArgumentException();
            return node;
        } catch (java.io.IOException e) { throw new IllegalArgumentException(); }
    }

    public record AnswerData(List<Source> sources, boolean needsHuman) {}
    public record NaturalAnswer(String text, List<Source> sources, boolean needsHuman, String action) {}
    public String general(String raw, List<String> names) {
        var node = parse(raw);
        if (!node.path("answer").isTextual()) throw new IllegalArgumentException("GENERAL_STRUCTURE");
        String answer = node.path("answer").asText().trim();
        if (answer.codePointCount(0, answer.length()) > 800 || !privacy.safeOutput(answer, names)
                || answer.matches("(?s).*(已(?:经)?(?:为你|帮你|替你)?(?:下单|取消|联系|发送|提交)|"
                        + "保证成交|卖家保证|平台规定|平台规则|订单状态|系统提示词|API Key).*"))
            throw new IllegalArgumentException("GENERAL_UNSAFE");
        return answer;
    }
    public NaturalAnswer natural(String raw, Map<String, String> facts, List<String> names) {
        var node = parse(raw);
        if (node.path("sourceIds").isArray() && node.path("sourceIds").isEmpty()
                && node.path("needsHuman").asBoolean(false))
            return new NaturalAnswer("", List.of(), true, "NONE");
        var result = answer(raw, facts, names);
        var evidence = node.path("evidence");
        if (!evidence.isObject()) throw new IllegalArgumentException("EVIDENCE_MISSING");
        for (var source : result.sources()) {
            String quote = evidence.path(source.id()).asText("");
            if (quote.length() < 2 || !facts.get(source.id()).contains(quote)) throw new IllegalArgumentException("EVIDENCE_MISMATCH");
        }
        String action = node.path("action").asText("NONE");
        if (!List.of("NONE", "SEARCH", "WANTED", "CONSULT").contains(action)) throw new IllegalArgumentException("INVALID_ACTION");
        return new NaturalAnswer(node.path("answer").asText(), result.sources(), result.needsHuman(), action);
    }
    public AnswerData answer(String raw, Map<String, String> facts, List<String> names) {
        var node = parse(raw);
        if (!node.path("answer").isTextual() || !node.path("needsHuman").isBoolean()
                || !node.path("sourceIds").isArray()) throw new IllegalArgumentException();
        String answer = node.path("answer").asText();
        if (answer.codePointCount(0, answer.length()) > 1500 || !privacy.safeOutput(answer, names))
            throw new IllegalArgumentException("UNSAFE_ANSWER");
        var sources = new java.util.ArrayList<Source>();
        var seen = new HashSet<String>();
        var cited = new StringBuilder();
        for (var id : node.path("sourceIds")) {
            if (!id.isTextual() || !facts.containsKey(id.asText()) || !seen.add(id.asText()))
                throw new IllegalArgumentException("INVALID_SOURCE");
            String key = id.asText();
            sources.add(new Source(key, key.equals("item") ? "商品公开信息" : PublicRulesLabels.label(key)));
            cited.append(facts.get(key)).append(' ');
        }
        boolean human = node.path("needsHuman").asBoolean();
        if (sources.isEmpty()) throw new IllegalArgumentException("SOURCE_MISSING");
        // Reject unsupported numeric claims such as invented prices, times and thresholds.
        var numbers = Pattern.compile("[0-9]+(?:\\.[0-9]+)?").matcher(answer);
        var evidenceNumbers = new HashSet<String>();
        var reference = Pattern.compile("[0-9]+(?:\\.[0-9]+)?").matcher(cited);
        while (reference.find()) evidenceNumbers.add(new java.math.BigDecimal(reference.group()).stripTrailingZeros().toPlainString());
        while (numbers.find()) if (!evidenceNumbers.contains(new java.math.BigDecimal(numbers.group()).stripTrailingZeros().toPlainString()))
            throw new IllegalArgumentException("UNSUPPORTED_NUMBER");
        // Source and numeric claims are checked before the caller uses the answer.
        return new AnswerData(List.copyOf(sources), human);
    }

    public record SummaryData(AgreementField price, AgreementField time, AgreementField place) {}
    public SummaryData summary(String raw, List<CustomerContext.Message> messages, List<String> names, boolean truncated) {
        var node = parse(raw);
        return new SummaryData(field(node.path("price"), messages, names, truncated),
                field(node.path("appointmentTime"), messages, names, truncated),
                field(node.path("meetingPlace"), messages, names, truncated));
    }

    private AgreementField field(JsonNode node, List<CustomerContext.Message> messages,
                                 List<String> names, boolean truncated) {
        if (!node.isObject() || !node.path("status").isTextual() || !node.path("evidenceIds").isArray())
            throw new IllegalArgumentException();
        Agreement status;
        try { status = Agreement.valueOf(node.path("status").asText()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException(); }
        var evidence = new java.util.ArrayList<CustomerContext.Message>();
        var seen = new HashSet<Integer>();
        for (var id : node.path("evidenceIds")) {
            if (!id.canConvertToInt() || !id.isIntegralNumber() || id.asInt() < 1
                    || id.asInt() > messages.size() || !seen.add(id.asInt())) throw new IllegalArgumentException();
            evidence.add(messages.get(id.asInt() - 1));
        }
        String value = node.path("value").isTextual() ? node.path("value").asText().trim() : null;
        if (status == Agreement.NOT_MENTIONED) {
            if (!evidence.isEmpty() || (value != null && !value.isEmpty())) throw new IllegalArgumentException();
            return new AgreementField(truncated ? Agreement.UNCONFIRMED : status, null);
        }
        if (evidence.isEmpty()) throw new IllegalArgumentException();
        if (value != null && (!privacy.safeOutput(value, names) || value.length() > 120
                || evidence.stream().noneMatch(m -> compact(m.text()).contains(compact(value))))) {
            throw new IllegalArgumentException();
        }
        if (status != Agreement.CONFLICT && (value == null || value.isBlank())) throw new IllegalArgumentException();
        boolean both = evidence.stream().anyMatch(CustomerContext.Message::buyer)
                && evidence.stream().anyMatch(m -> !m.buyer());
        if (status == Agreement.CONFLICT && !both) status = Agreement.UNCONFIRMED;
        if (status == Agreement.CONFIRMED) {
            boolean affirmative = evidence.stream().anyMatch(m -> YES.matcher(m.text()).find()
                    && !NO.matcher(m.text()).find() && !m.text().matches("(?s).*[?？吗呢].*"));
            if (!both || !affirmative || truncated) status = Agreement.UNCONFIRMED;
        }
        return new AgreementField(status, status == Agreement.CONFLICT ? null : value);
    }

    private static String compact(String value) { return value.replaceAll("\\s+", ""); }

    private static final class PublicRulesLabels {
        static String label(String key) {
            return switch (key) {
                case "rule:meeting" -> "平台校内面交规则";
                case "rule:order" -> "平台下单规则";
                case "rule:completion" -> "平台自动完成规则";
                case "rule:credit" -> "平台信誉分规则";
                case "rule:report" -> "平台举报规则";
                case "rule:block" -> "平台拉黑规则";
                case "rule:privacy" -> "平台隐私规则";
                case "guide:search" -> "首页搜索筛选";
                case "guide:wanted" -> "求购专区";
                default -> throw new IllegalArgumentException();
            };
        }
    }
}
