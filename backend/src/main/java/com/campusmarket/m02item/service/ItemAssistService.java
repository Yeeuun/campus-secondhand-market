package com.campusmarket.m02item.service;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m02item.dto.ItemAssistRequest;
import com.campusmarket.m02item.dto.ItemAssistResponse;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.PriceStats;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** V2.10 BR-P2-12-01：图片识别失败或超时统一提示语，前端原样展示。 */
    public static final String BUSY_NOTICE = "AI 助手暂忙，请手动填写";

    private static final Logger log = LoggerFactory.getLogger(ItemAssistService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int TITLE_MAX = 40;
    /** V2.10 FR-P2-12-01：描述草稿不超过 100 字。 */
    private static final int DESCRIPTION_MAX = 100;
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
            descriptionSuggestion（字符串，不超过 100 字）、tips（字符串数组，最多 4 条）。
            规则：只依据用户提供的信息整理，不得编造品牌、型号、购入时间、价格或瑕疵；
            若附带商品图片，只描述图片中确实可见的外观、配件与磨损情况，看不清的信息一律用【待补充】占位；
            不确定的信息用【待补充】占位；不得输出微信、QQ、手机号、邮箱或外部链接。""";

    private final ObjectProvider<AiGateway> gateway;
    private final ObjectProvider<CategoryQueryPort> categories;
    private final ObjectProvider<ItemRepository> itemRepository;
    private final ObjectProvider<AssistImageReader> imageReader;

    @Autowired
    public ItemAssistService(ObjectProvider<AiGateway> gateway,
                             ObjectProvider<CategoryQueryPort> categories,
                             ObjectProvider<ItemRepository> itemRepository,
                             ObjectProvider<AssistImageReader> imageReader) {
        this.gateway = gateway;
        this.categories = categories;
        this.itemRepository = itemRepository;
        this.imageReader = imageReader;
    }

    /** 兼容既有装配：没有图片读取器时按纯文本处理。 */
    public ItemAssistService(ObjectProvider<AiGateway> gateway,
                             ObjectProvider<CategoryQueryPort> categories,
                             ObjectProvider<ItemRepository> itemRepository) {
        this(gateway, categories, itemRepository, null);
    }

    /** 兼容既有单测：不注入历史成交查询时参考价回退品类默认区间。 */
    public ItemAssistService(ObjectProvider<AiGateway> gateway, ObjectProvider<CategoryQueryPort> categories) {
        this(gateway, categories, null, null);
    }

    public ItemAssistResponse assist(ItemAssistRequest request) {
        ItemAssistRequest safe = request == null
                ? new ItemAssistRequest(null, null, null, null, null)
                : request;
        String conditionTerm = termFor(safe.condition());
        PriceRange priceRange = priceRange(safe.categoryId(), safe.condition());
        AiGateway ai = gateway.getIfAvailable();
        boolean aiAvailable = ai != null && ai.availability(CAPABILITY) == AiGateway.Availability.AVAILABLE;
        // V2.10 BR-P2-12-01：图片识别失败、模型超时或调用失败时提示“AI 助手暂忙，请手动填写”
        String notice = null;
        if (aiAvailable) {
            AssistImageReader reader = imageReader == null ? null : imageReader.getIfAvailable();
            List<AiRequest.Part> images = readImages(safe.imageUrls(), reader);
            if (reader != null && hasUploadedImages(safe.imageUrls()) && images.isEmpty()) {
                // 卖家传了图却没有一张读得出来：不拿纯文本结果冒充看图结果，直接退回本地规则
                notice = BUSY_NOTICE;
                log.info("M12 发布辅助图片全部读取失败，回退本地规则");
            } else {
                try {
                    ItemAssistResponse fromAi = askAi(ai, safe, conditionTerm, images);
                    if (fromAi != null) {
                        return withPrice(fromAi, priceRange);
                    }
                    notice = BUSY_NOTICE;
                    log.info("M12 发布辅助模型输出不可用，回退本地规则");
                } catch (RuntimeException failure) {
                    notice = BUSY_NOTICE;
                    String reason = failure instanceof AiException aiError
                            ? aiError.code().name() : failure.getClass().getSimpleName();
                    log.warn("M12 发布辅助模型调用失败，回退本地规则: {}", reason);
                }
            }
        }
        return withPrice(local(safe, conditionTerm, aiAvailable), priceRange, notice);
    }

    /** 卖家是否真的选了图（空白项不算）。 */
    private static boolean hasUploadedImages(List<String> imageUrls) {
        return imageUrls != null && imageUrls.stream().anyMatch(url -> url != null && !url.isBlank());
    }

    private static ItemAssistResponse withPrice(ItemAssistResponse base, PriceRange price) {
        return withPrice(base, price, null);
    }

    private static ItemAssistResponse withPrice(ItemAssistResponse base, PriceRange price, String notice) {
        return new ItemAssistResponse(base.source(), base.aiAvailable(), base.conditionTerm(),
                base.titleSuggestion(), base.descriptionSuggestion(), base.tips(),
                price.min(), price.max(), price.sampleCount(), price.basis(), notice);
    }

    /**
     * 校内行情参考价（FR-P2-12-02）：优先取同品类 + 同成色已售成交均价；
     * 无同成色样本时取同品类已售均价按成色系数折算；仍无历史时回退品类基础区间。
     * 全程本地数据库计算，不调用外部 API。
     */
    PriceRange priceRange(Long categoryId, Integer condition) {
        ItemRepository repository = itemRepository == null ? null : itemRepository.getIfAvailable();
        if (repository != null && categoryId != null) {
            try {
                PriceStats sameCondition = repository.findSoldPriceStats(categoryId, condition);
                if (sameCondition != null && sameCondition.count() > 0 && sameCondition.averagePrice() != null) {
                    return buildRange(sameCondition.averagePrice(), BigDecimal.ONE, sameCondition.count(),
                            "校内同品类同成色已售成交均价（" + sameCondition.count() + " 笔）");
                }
                PriceStats categoryStats = repository.findSoldPriceStats(categoryId, null);
                if (categoryStats != null && categoryStats.count() > 0 && categoryStats.averagePrice() != null) {
                    return buildRange(categoryStats.averagePrice(), conditionFactor(condition),
                            categoryStats.count(), "校内同品类已售成交均价按成色折算（"
                                    + categoryStats.count() + " 笔）");
                }
            } catch (RuntimeException ignored) {
                // 历史成交查询不可用时继续走品类默认区间
            }
        }
        BigDecimal[] base = categoryBase(categoryId);
        BigDecimal factor = conditionFactor(condition);
        BigDecimal low = base[0].multiply(factor).setScale(2, RoundingMode.HALF_UP);
        BigDecimal high = base[1].multiply(factor).setScale(2, RoundingMode.HALF_UP);
        return new PriceRange(low, high.max(low), 0, "校内同品类参考区间（暂无已售样本，按成色估算）");
    }

    private static PriceRange buildRange(BigDecimal average, BigDecimal factor, long count, String basis) {
        BigDecimal low = average.multiply(new BigDecimal("0.85")).multiply(factor)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal high = average.multiply(new BigDecimal("1.15")).multiply(factor)
                .setScale(2, RoundingMode.HALF_UP);
        if (low.signum() < 0) {
            low = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (high.compareTo(low) < 0) {
            high = low;
        }
        return new PriceRange(low, high, (int) Math.min(Integer.MAX_VALUE, count), basis);
    }

    private static BigDecimal conditionFactor(Integer condition) {
        if (condition == null) {
            return new BigDecimal("0.90");
        }
        return switch (condition) {
            case 1 -> new BigDecimal("1.10");
            case 2 -> BigDecimal.ONE;
            case 3 -> new BigDecimal("0.85");
            case 4 -> new BigDecimal("0.65");
            default -> new BigDecimal("0.90");
        };
    }

    private static BigDecimal[] categoryBase(Long categoryId) {
        if (categoryId == null) {
            return new BigDecimal[]{new BigDecimal("10.00"), new BigDecimal("80.00")};
        }
        long id = categoryId;
        if (id == 1L) {
            return new BigDecimal[]{new BigDecimal("15.00"), new BigDecimal("45.00")};
        }
        if (id == 2L) {
            return new BigDecimal[]{new BigDecimal("30.00"), new BigDecimal("150.00")};
        }
        if (id == 3L) {
            return new BigDecimal[]{new BigDecimal("10.00"), new BigDecimal("60.00")};
        }
        if (id == 4L) {
            return new BigDecimal[]{new BigDecimal("25.00"), new BigDecimal("120.00")};
        }
        return new BigDecimal[]{new BigDecimal("10.00"), new BigDecimal("80.00")};
    }

    private record PriceRange(BigDecimal min, BigDecimal max, Integer sampleCount, String basis) {
    }

    // ---------------- AI 调用 ----------------

    private ItemAssistResponse askAi(AiGateway ai, ItemAssistRequest request, String conditionTerm,
                                     List<AiRequest.Part> images) {
        String categoryName = categoryName(request.categoryId());
        StringBuilder userText = new StringBuilder("标题与描述：")
                .append(ItemAuditRedactor.itemText(request.title(), request.description()))
                .append("\n成色：").append(conditionTerm.isEmpty() ? "未选择" : conditionTerm);
        if (!categoryName.isEmpty()) {
            userText.append("\n分类：").append(categoryName);
        }
        List<AiRequest.Part> parts = new ArrayList<>();
        parts.add(new AiRequest.Text(userText.toString()));
        // FR-P2-12-01：把用户已上传的商品图一起送进模型；不可用的图片已在读取阶段跳过
        if (images != null && !images.isEmpty()) {
            parts.add(new AiRequest.Text("以下是用户已上传的商品图片，请据此补充可见信息："));
            parts.addAll(images);
        }
        AiResponse response = ai.complete(CAPABILITY, new AiRequest(List.of(
                AiRequest.Message.text(AiRequest.Role.SYSTEM, AI_SYSTEM_PROMPT),
                new AiRequest.Message(AiRequest.Role.USER, parts))));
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

    /** 读取用户已上传图片，最多 9 张（与发布页 1~9 张一致）；读取器缺失或全部不可用时返回空列表。 */
    private List<AiRequest.Part> readImages(List<String> imageUrls, AssistImageReader reader) {
        if (imageUrls == null || imageUrls.isEmpty()) {
            return List.of();
        }
        if (reader == null) {
            return List.of();
        }
        try {
            List<AiRequest.Part> parts = reader.read(imageUrls);
            return parts == null ? List.of() : parts;
        } catch (RuntimeException failure) {
            log.debug("M12 发布辅助图片读取失败，降级为纯文本: {}", failure.getClass().getSimpleName());
            return List.of();
        }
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
        int imageCount = request.imageUrls() == null ? 0 : (int) request.imageUrls().stream()
                .filter(url -> url != null && !url.isBlank()).limit(9).count();
        if (title.isEmpty()) {
            tips.add(imageCount > 0
                    ? "已收到 " + imageCount + " 张图片；未配置视觉模型时请手动填写物品名称与品牌型号"
                    : "先填写物品名称，再生成标题建议");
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
        // V2.10：草稿控制在 100 字内，模板本身足够短，用户原文过长时按长度截断
        if (conditionTerm.isEmpty()) {
            out.append("【成色】【待补充：请选择成色】。\n");
        } else {
            String detail = CONDITION_DETAILS.getOrDefault(condition, "请如实描述外观与功能状态");
            out.append("【成色】").append(conditionTerm).append("：").append(detail).append("\n");
        }
        out.append("【瑕疵】【待补充：位置与程度】\n");
        out.append("【交易方式】校内面交，可当面验货。");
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