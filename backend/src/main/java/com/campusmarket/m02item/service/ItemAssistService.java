package com.campusmarket.m02item.service;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m02item.dto.ItemAssistRequest;
import com.campusmarket.m02item.dto.ItemAssistResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * M12 发布辅助：根据已填写的标题、描述与成色生成标题/描述建议和成色术语。
 *
 * <p>已配置公共 AI 网关（{@code campus.ai.routes.m12}）且网关可用时调用模型；
 * 未配置、限流、熔断、超时或输出不合法时自动回退本地规则，前端始终可引导用户手工填写
 * （见 docs/AI_GATEWAY.md「业务接入」）。本服务只给建议，不修改商品数据、不代替用户提交。</p>
 */
@Service
public class ItemAssistService {

    public static final String CAPABILITY = "m12";

    private static final Logger log = LoggerFactory.getLogger(ItemAssistService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int TITLE_MAX = 40;
    private static final int DESCRIPTION_MAX = 1000;
    private static final int TIPS_MAX = 4;

    /** 成色码 1~4 对应 SRS V1.3 的成色全称。 */
    private static final Map<Integer, String> CONDITION_TERMS = Map.of(
            1, "全新",
            2, "几乎全新",
            3, "轻微使用痕迹",
            4, "明显使用痕迹");
    private static final Map<Integer, String> CONDITION_DETAILS = Map.of(
            1, "全新未使用，包装与配件齐全",
            2, "几乎全新，仅拆封或试用过一两次，无明显使用痕迹",
            3, "轻微使用痕迹，边角或表面有少量使用痕迹，不影响正常使用",
            4, "明显使用痕迹，有可见磨损但功能正常");

    private static final String AI_SYSTEM_PROMPT = """
            你是校园二手交易平台的商品发布辅助助手。只输出一个 JSON 对象，不要输出解释或 Markdown。
            JSON 字段：titleSuggestion（字符串，不超过 40 字，不含联系方式）、
            descriptionSuggestion（字符串，不超过 1000 字）、tips（字符串数组，最多 4 条）。
            规则：只依据用户提供的信息整理，不得编造品牌、型号、购入时间、价格或瑕疵；
            不确定的信息用【待补充】占位；不得输出微信、QQ、手机号、邮箱或外部链接。""";

    private final ObjectProvider<AiGateway> gateway;
    private final ObjectProvider<CategoryQueryPort> categories;

    public ItemAssistService(ObjectProvider<AiGateway> gateway, ObjectProvider<CategoryQueryPort> categories) {
        this.gateway = gateway;
        this.categories = categories;
    }

    public ItemAssistResponse assist(ItemAssistRequest request) {
        ItemAssistRequest safe = request == null
                ? new ItemAssistRequest(null, null, null, null)
                : request;
        String conditionTerm = termFor(safe.condition());
        AiGateway ai = gateway.getIfAvailable();
        boolean aiAvailable = ai != null && ai.availability(CAPABILITY) == AiGateway.Availability.AVAILABLE;
        if (aiAvailable) {
            try {
                ItemAssistResponse fromAi = askAi(ai, safe, conditionTerm);
                if (fromAi != null) {
                    return fromAi;
                }
                log.info("M12 发布辅助模型输出不可用，回退本地规则");
            } catch (RuntimeException failure) {
                String reason = failure instanceof AiException aiError
                        ? aiError.code().name() : failure.getClass().getSimpleName();
                log.warn("M12 发布辅助模型调用失败，回退本地规则: {}", reason);
            }
        }
        return local(safe, conditionTerm, aiAvailable);
    }

    // ---------------- AI 调用 ----------------

    private ItemAssistResponse askAi(AiGateway ai, ItemAssistRequest request, String conditionTerm) {
        String categoryName = categoryName(request.categoryId());
        StringBuilder userText = new StringBuilder("标题与描述：")
                .append(ItemAuditRedactor.itemText(request.title(), request.description()))
                .append("\n成色：").append(conditionTerm.isEmpty() ? "未选择" : conditionTerm);
        if (!categoryName.isEmpty()) {
            userText.append("\n分类：").append(categoryName);
        }
        AiResponse response = ai.complete(CAPABILITY, new AiRequest(List.of(
                AiRequest.Message.text(AiRequest.Role.SYSTEM, AI_SYSTEM_PROMPT),
                AiRequest.Message.text(AiRequest.Role.USER, userText.toString()))));
        if (response == null || response.text() == null || response.text().isBlank()) {
            return null;
        }
        JsonNode node = parseJson(response.text());
        if (node == null) {
            return null;
        }
        String title = collapse(node.path("titleSuggestion").asText(""));
        String description = text(node.path("descriptionSuggestion").asText(""));
        if (title.isEmpty() && description.isEmpty()) {
            return null;
        }
        List<String> tips = tips(node.path("tips"));
        if (tips.isEmpty()) {
            tips = defaultTips();
        }
        String term = conditionTerm.isEmpty() ? collapse(node.path("conditionTerm").asText("")) : conditionTerm;
        return new ItemAssistResponse("ai", true, term,
                limit(withCondition(title, term), TITLE_MAX),
                limit(description, DESCRIPTION_MAX),
                tips);
    }

    private String categoryName(Long categoryId) {
        if (categoryId == null) {
            return "";
        }
        CategoryQueryPort port = categories.getIfAvailable();
        if (port == null) {
            return "";
        }
        try {
            String name = port.findName(categoryId);
            return name == null ? "" : name.trim();
        } catch (RuntimeException missingCategories) {
            return "";
        }
    }

    private static JsonNode parseJson(String raw) {
        String value = raw.trim();
        int fence = value.indexOf("```");
        if (fence >= 0) {
            int firstNewline = value.indexOf('\n', fence);
            if (firstNewline > 0) {
                value = value.substring(firstNewline + 1);
            }
            int closing = value.lastIndexOf("```");
            if (closing >= 0) {
                value = value.substring(0, closing);
            }
            value = value.trim();
        }
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return MAPPER.readTree(value.substring(start, end + 1));
        } catch (Exception invalidJson) {
            return null;
        }
    }

    // ---------------- 本地规则兜底 ----------------

    private ItemAssistResponse local(ItemAssistRequest request, String conditionTerm, boolean aiAvailable) {
        String title = collapse(request.title());
        String titleSuggestion = title.isEmpty() ? "" : limit(withCondition(title, conditionTerm), TITLE_MAX);
        String descriptionSuggestion = localDescription(request.description(), conditionTerm, request.condition());

        List<String> tips = new ArrayList<>();
        if (title.isEmpty()) {
            tips.add("先填写物品名称，再生成标题建议");
        }
        if (conditionTerm.isEmpty()) {
            tips.add("选择成色后可自动带出对应成色术语");
        }
        tips.add("补充瑕疵位置与程度，可减少沟通成本");
        tips.add("写明校内面交地点与可验货时间");
        tips.add("不要填写微信、QQ、手机号等站外联系方式");
        return new ItemAssistResponse("local", aiAvailable, conditionTerm,
                titleSuggestion, descriptionSuggestion,
                tips.subList(0, Math.min(TIPS_MAX, tips.size())));
    }

    private static String localDescription(String rawDescription, String conditionTerm, Integer condition) {
        String base = text(rawDescription);
        StringBuilder out = new StringBuilder();
        if (!base.isEmpty()) {
            out.append(base);
            if (out.charAt(out.length() - 1) != '\n') {
                out.append('\n');
            }
        }
        if (conditionTerm.isEmpty()) {
            out.append("【成色】【待补充：请选择成色，如全新/几乎全新/轻微使用痕迹/明显使用痕迹】。\n");
        } else {
            String detail = CONDITION_DETAILS.getOrDefault(condition, "请如实描述外观与功能状态");
            out.append("【成色】").append(conditionTerm).append("：").append(detail).append("。\n");
        }
        out.append("【瑕疵】请如实说明瑕疵位置与程度；无明显瑕疵可写“无明显瑕疵”。\n");
        out.append("【交易方式】校内面交，可当面验货；交易地点：【待补充，如图书馆门口/宿舍楼下】。");
        return limit(out.toString(), DESCRIPTION_MAX);
    }

    private static List<String> defaultTips() {
        return List.of("补充瑕疵位置与程度，可减少沟通成本", "写明校内面交地点与可验货时间",
                "不要填写微信、QQ、手机号等站外联系方式");
    }

    private static List<String> tips(JsonNode node) {
        List<String> tips = new ArrayList<>();
        if (node != null && node.isArray()) {
            for (JsonNode tip : node) {
                String value = collapse(tip.asText(""));
                if (!value.isEmpty() && tips.size() < TIPS_MAX) {
                    tips.add(value);
                }
            }
        }
        return tips;
    }

    // ---------------- 文本工具 ----------------

    private static String termFor(Integer condition) {
        return condition == null ? "" : CONDITION_TERMS.getOrDefault(condition, "");
    }

    /** 把成色术语补进标题（标题已包含任何成色词时不重复追加）。 */
    private static String withCondition(String title, String conditionTerm) {
        if (title.isEmpty() || conditionTerm.isEmpty()) {
            return title;
        }
        for (String term : CONDITION_TERMS.values()) {
            if (title.contains(term)) {
                return title;
            }
        }
        String candidate = title + " " + conditionTerm;
        return candidate.length() <= TITLE_MAX ? candidate : title;
    }

    /** 脱敏、压缩空白。 */
    private static String text(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return ItemAuditRedactor.itemText(null, value).trim();
    }

    private static String collapse(String value) {
        String cleaned = text(value);
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}