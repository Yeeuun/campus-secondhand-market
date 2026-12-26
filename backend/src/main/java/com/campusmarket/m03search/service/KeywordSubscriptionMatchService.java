package com.campusmarket.m03search.service;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m02item.service.SubscriptionMatchPort;
import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import com.campusmarket.m03search.entity.KeywordSubscription;
import com.campusmarket.m03search.repository.KeywordSubscriptionRepository;
import com.campusmarket.m13block.service.BlockService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 关键词订阅匹配（M03）：发布商品时找出订阅了相关关键词、且未被本人/拉黑过滤的收件人。
 *
 * <p>匹配分两段：AI 语义扩展在发布事务外调用 {@code m11} 路由（带脱敏、失败和未配置时回退
 * 本地同义词）；本地关键词匹配与拉黑过滤在发布事务内完成，且不等待任何外部网络请求。</p>
 */
@Service
public class KeywordSubscriptionMatchService implements SubscriptionMatchPort {

    public static final String CAPABILITY = "m11";

    private static final Logger log = LoggerFactory.getLogger(KeywordSubscriptionMatchService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int AI_KEYWORDS_MAX = 12;
    private static final int EXPANDED_KEYWORDS_MAX = 24;
    private static final int MAX_AI_TEXT = 1200;

    private static final Pattern CREDENTIAL = Pattern.compile(
            "(?i)(?:authorization\\s*[:=]\\s*(?:bearer\\s+)?|(?:password|passwd|pwd|token|session(?:id)?|cookie|密码|验证码|登录凭证)\\s*[:：=是为]\\s*)[^\\s,，;；]+");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+\\s*@\\s*[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+?86[ -]?)?1(?:[ -]?[0-9]){10}(?![0-9])");
    private static final Pattern CONTACT = Pattern.compile(
            "(?i)(?:微信|威信|薇信|wechat|weixin|wx|扣扣|qq|电话|手机|联系号码)\\s*[:：号码是为=加+\\s-]*[a-z0-9_-]{3,}|https?://[^\\s，。；]+|www\\.[^\\s，。；]+");

    /**
     * 本地语义同义词组：不依赖模型也能把常见校园二手表达关联起来。
     * 全部使用 NFKC 小写后的写法。
     */
    private static final List<List<String>> SYNONYM_GROUPS = List.of(
            List.of("教材", "课本", "教科书", "书籍"),
            List.of("高数", "高等数学"),
            List.of("线代", "线性代数"),
            List.of("四级", "英语四级", "四六级", "cet4", "cet-4"),
            List.of("六级", "英语六级", "四六级", "cet6", "cet-6"),
            List.of("耳机", "蓝牙耳机", "耳麦"),
            List.of("鼠标", "无线鼠标"),
            List.of("键盘", "机械键盘"),
            List.of("充电器", "充电头", "快充"),
            List.of("数据线", "充电线"),
            List.of("电脑", "笔记本", "笔记本电脑"),
            List.of("平板", "ipad"),
            List.of("自行车", "单车"),
            List.of("台灯", "小台灯", "护眼灯"),
            List.of("水杯", "保温杯", "杯子"),
            List.of("风扇", "小风扇", "电风扇"),
            List.of("雨伞", "折叠伞"),
            List.of("手机", "智能手机"),
            List.of("显示器", "屏幕"),
            List.of("书包", "背包"));

    private static final String AI_SYSTEM_PROMPT = """
            你是校园二手交易平台的关键词订阅匹配助手。根据商品标题与描述，提取最多 12 个可能被用户订阅的检索关键词或同义表达。
            只输出一个 JSON 对象，不要输出解释或 Markdown，格式为 {"keywords":["关键词1","关键词2"]}。
            要求：每个关键词 2~16 字；只依据用户提供的信息，不编造品牌、型号、成色、价格；
            不输出微信、QQ、手机号、邮箱、链接等联系方式。""";

    private final KeywordSubscriptionRepository repository;
    private final ObjectProvider<AiGateway> aiGateway;
    private final ObjectProvider<BlockService> blockService;
    /** M13 未装配只在首次调用时告警。 */
    private final java.util.concurrent.atomic.AtomicBoolean blockAbsentWarned =
            new java.util.concurrent.atomic.AtomicBoolean();

    public KeywordSubscriptionMatchService(KeywordSubscriptionRepository repository,
                                           ObjectProvider<AiGateway> aiGateway,
                                           ObjectProvider<BlockService> blockService) {
        this.repository = repository;
        this.aiGateway = aiGateway;
        this.blockService = blockService;
    }

    // ---------------- 事务外语义扩展 ----------------

    @Override
    public List<String> semanticKeywordsOutsideTransaction(String title, String description) {
        String itemText = combinedText(title, description);
        List<String> local = localExpansion(itemText);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            // 防御式兜底：即使调用方误在事务内调用，也绝不等待外部模型
            log.warn("M11 语义扩展在活动事务内被调用，已跳过模型并降级为本地同义词");
            return local;
        }
        AiGateway gateway = aiGateway.getIfAvailable();
        if (gateway == null || gateway.availability(CAPABILITY) != AiGateway.Availability.AVAILABLE) {
            return local;
        }
        try {
            List<String> aiTerms = askAi(gateway, title, description);
            if (aiTerms.isEmpty()) {
                return local;
            }
            LinkedHashSet<String> merged = new LinkedHashSet<>(aiTerms);
            merged.addAll(local);
            return List.copyOf(merged).subList(0, Math.min(EXPANDED_KEYWORDS_MAX, merged.size()));
        } catch (RuntimeException failure) {
            String reason = failure instanceof AiException aiError
                    ? aiError.code().name() : failure.getClass().getSimpleName();
            log.warn("M11 语义扩展模型调用失败，降级为本地同义词: {}", reason);
            return local;
        }
    }

    private List<String> askAi(AiGateway gateway, String title, String description) {
        String redacted = redact(combinedText(title, description));
        AiResponse response = gateway.complete(CAPABILITY, new AiRequest(List.of(
                AiRequest.Message.text(AiRequest.Role.SYSTEM, AI_SYSTEM_PROMPT),
                AiRequest.Message.text(AiRequest.Role.USER, "商品标题与描述：\n" + redacted))));
        if (response == null || response.text() == null || response.text().isBlank()) {
            return List.of();
        }
        JsonNode node = parseJson(response.text());
        if (node == null) {
            return List.of();
        }
        JsonNode keywords = node.path("keywords");
        if (!keywords.isArray()) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (JsonNode item : keywords) {
            String value = normalize(item.asText(""));
            if (value.length() >= 2 && value.length() <= 30) {
                result.add(value);
                if (result.size() >= AI_KEYWORDS_MAX) {
                    break;
                }
            }
        }
        return List.copyOf(result);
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

    // ---------------- 事务内本地匹配 ----------------

    @Override
    public List<Long> matchRecipientIds(long sellerId, Long categoryId, BigDecimal price,
                                        String title, String description, List<String> expandedKeywords) {
        List<KeywordSubscription> candidates = repository.findEnabledCandidates(categoryId, price);
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> expanded = new LinkedHashSet<>();
        if (expandedKeywords != null) {
            for (String term : expandedKeywords) {
                String normalized = normalize(term);
                if (!normalized.isEmpty()) {
                    expanded.add(normalized);
                }
            }
        }
        String itemText = combinedText(title, description);
        String searchable = expanded.isEmpty()
                ? itemText
                : itemText + " " + String.join(" ", expanded);

        TreeSet<Long> recipients = new TreeSet<>();
        for (KeywordSubscription subscription : candidates) {
            if (subscription == null || !subscription.enabled()) {
                continue;
            }
            Long userId = subscription.userId();
            if (userId == null || userId <= 0 || userId == sellerId) {
                continue;
            }
            if (subscription.categoryId() != null && !subscription.categoryId().equals(categoryId)) {
                continue;
            }
            if (subscription.maxPrice() != null && price != null
                    && subscription.maxPrice().compareTo(price) < 0) {
                continue;
            }
            if (keywordMatches(subscription.keyword(), searchable)) {
                recipients.add(userId);
            }
        }
        return new ArrayList<>(recipients);
    }

    /** 关键词归一化后做包含匹配；关键词含空格时也允许所有词项分别出现。 */
    private static boolean keywordMatches(String rawKeyword, String normalizedSearchable) {
        String keyword = normalize(rawKeyword);
        if (keyword.isEmpty()) {
            return false;
        }
        if (normalizedSearchable.contains(keyword)) {
            return true;
        }
        String[] tokens = keyword.split(" ");
        if (tokens.length <= 1) {
            return false;
        }
        for (String token : tokens) {
            if (!token.isEmpty() && !normalizedSearchable.contains(token)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<Long> excludeBlockedRecipients(long sellerId, List<Long> recipientIds) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            return List.of();
        }
        TreeSet<Long> ordered = new TreeSet<>();
        for (Long id : recipientIds) {
            if (id != null && id > 0 && id != sellerId) {
                ordered.add(id);
            }
        }
        if (ordered.isEmpty()) {
            return List.of();
        }
        BlockService blocks = blockService.getIfAvailable();
        if (blocks == null) {
            if (blockAbsentWarned.compareAndSet(false, true)) {
                log.warn("M13 拉黑服务未装配：本次订阅通知不做拉黑过滤（该部署不含 M13）");
            }
            return new ArrayList<>(ordered);
        }
        try {
            Set<Long> blocked = blocks.blockedRelations(sellerId, ordered);
            if (blocked == null) {
                log.warn("M13 拉黑关系返回 null，无法确认过滤范围，本次订阅通知降级为不发送");
                return List.of();
            }
            if (blocked.isEmpty()) {
                return new ArrayList<>(ordered);
            }
            List<Long> allowed = new ArrayList<>();
            for (Long id : ordered) {
                if (!blocked.contains(id)) {
                    allowed.add(id);
                }
            }
            return allowed;
        } catch (RuntimeException failure) {
            // 拉黑关系无法确认时宁可本次不发通知，也不向存在任一方向拉黑关系的用户推送
            log.warn("M13 拉黑关系查询失败，本次订阅通知降级为不发送: {}", failure.getClass().getSimpleName());
            return List.of();
        }
    }

    // ---------------- 同义词与文本工具 ----------------

    private static List<String> localExpansion(String normalizedItemText) {
        LinkedHashSet<String> expanded = new LinkedHashSet<>();
        if (normalizedItemText.isEmpty()) {
            return List.of();
        }
        for (List<String> group : SYNONYM_GROUPS) {
            boolean hit = false;
            for (String term : group) {
                if (normalizedItemText.contains(term)) {
                    hit = true;
                    break;
                }
            }
            if (hit) {
                for (String term : group) {
                    if (!normalizedItemText.contains(term)) {
                        expanded.add(term);
                    }
                }
            }
        }
        if (expanded.size() > EXPANDED_KEYWORDS_MAX) {
            return new ArrayList<>(expanded).subList(0, EXPANDED_KEYWORDS_MAX);
        }
        return new ArrayList<>(expanded);
    }

    private static String combinedText(String title, String description) {
        return normalize((title == null ? "" : title) + " " + (description == null ? "" : description));
    }

    private static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
                .replaceAll("[\\p{Cf}]", "");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("[\\s\\u3000]+", " ").trim();
    }

    private static String redact(String raw) {
        String value = Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFKC)
                .replaceAll("[\\p{Cf}]", "");
        value = CREDENTIAL.matcher(value).replaceAll("[凭证已脱敏]");
        value = EMAIL.matcher(value).replaceAll("[邮箱已脱敏]");
        value = PHONE.matcher(value).replaceAll("[电话已脱敏]");
        value = CONTACT.matcher(value).replaceAll("[联系方式已脱敏]");
        value = value.trim();
        return value.length() <= MAX_AI_TEXT ? value : value.substring(0, MAX_AI_TEXT);
    }
}