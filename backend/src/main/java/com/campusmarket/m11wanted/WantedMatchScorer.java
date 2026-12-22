package com.campusmarket.m11wanted;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * M11 本地语义撮合评分（不依赖外部模型，满足 BR-P2-11-02 的降级能力）：
 * 分类相同作为基础匹配，叠加标题/描述关键词与同义词重合、成色与预算约束加权。
 */
public final class WantedMatchScorer {

    private static final Set<String> STOP_BIGRAMS = Set.of(
            "求购", "收购", "闲置", "二手", "成色", "面交", "校内", "以上", "以下", "左右",
            "要求", "可以", "联系", "价格", "预算", "一个", "需要", "有的", "出的", "想收");
    private static final List<List<String>> SYNONYM_GROUPS = List.of(
            List.of("高数", "高等数学", "数学"),
            List.of("教材", "课本", "书"),
            List.of("电脑", "笔记本", "计算机"),
            List.of("手机", "智能机"),
            List.of("耳机", "耳麦", "蓝牙耳机"),
            List.of("充电宝", "移动电源"),
            List.of("自行车", "单车", "代步车"),
            List.of("台灯", "护眼灯"),
            List.of("键盘", "机械键盘"),
            List.of("鼠标", "无线鼠标"));

    private WantedMatchScorer() {
    }

    /** 分类 + 关键词 + 成色 + 预算综合评分；0 表示不匹配。 */
    public static int scoreItem(WantedPost wanted, WantedItemMatchPort.ItemMatch item) {
        if (wanted == null || item == null) {
            return 0;
        }
        int score = 0;
        boolean sameCategory = wanted.categoryId() != null && wanted.categoryId().equals(item.categoryId());
        if (sameCategory) {
            score += 40;
        }
        int titleOverlap = overlapScore(text(wanted.title()), text(item.title()));
        int textOverlap = overlapScore(text(wanted.title()) + " " + text(wanted.description()),
                text(item.title()) + " " + text(item.description()));
        // 跨分类只在标题语义确实相近时匹配，避免仅凭描述里的通用词误召回
        if (!sameCategory && titleOverlap == 0) {
            return 0;
        }
        if (score == 0 && textOverlap == 0) {
            return 0;
        }
        score += Math.min(40, Math.max(titleOverlap, textOverlap));
        if (wanted.conditionExpectation() != null && item.condition() != null) {
            if (item.condition().equals(wanted.conditionExpectation())) {
                score += 12;
            } else if (item.condition() <= wanted.conditionExpectation()) {
                score += 10; // 商品成色优于期望
            }
        }
        if (wanted.maxPrice() != null && item.price() != null) {
            if (item.price().compareTo(wanted.maxPrice()) <= 0) {
                score += 10;
            } else if (item.price().compareTo(wanted.maxPrice().multiply(new java.math.BigDecimal("1.20"))) <= 0) {
                score += 4; // 略超预算仍可联系议价
            }
        }
        return score;
    }

    /** 卖家发布商品时匹配求购帖：分类 + 关键词 + 预算 + 成色期望。 */
    public static int scoreWanted(WantedPost wanted,
                                  Long categoryId,
                                  String title,
                                  String description,
                                  java.math.BigDecimal price,
                                  Integer condition) {
        if (wanted == null) {
            return 0;
        }
        int score = 0;
        boolean sameCategory = categoryId != null && categoryId.equals(wanted.categoryId());
        if (sameCategory) {
            score += 40;
        }
        int titleOverlap = overlapScore(text(title), text(wanted.title()));
        int textOverlap = overlapScore(text(title) + " " + text(description),
                text(wanted.title()) + " " + text(wanted.description()));
        if (!sameCategory && titleOverlap == 0) {
            return 0;
        }
        if (score == 0 && textOverlap == 0) {
            return 0;
        }
        score += Math.min(40, Math.max(titleOverlap, textOverlap));
        if (wanted.conditionExpectation() != null && condition != null
                && condition <= wanted.conditionExpectation()) {
            score += 8;
        }
        if (wanted.maxPrice() != null && price != null) {
            if (price.compareTo(wanted.maxPrice()) <= 0) {
                score += 10;
            } else if (price.compareTo(wanted.maxPrice().multiply(new java.math.BigDecimal("1.20"))) <= 0) {
                score += 4;
            }
        }
        return score;
    }

    /** 语义相近词归并后再算 bigram / 英文词重合分。 */
    static int overlapScore(String first, String second) {
        Set<String> a = tokens(first);
        Set<String> b = tokens(second);
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int hits = 0;
        for (String token : a) {
            if (b.contains(token)) {
                hits++;
            }
        }
        return hits * 12;
    }

    static Set<String> tokens(String raw) {
        String text = normalize(raw);
        if (text.isEmpty()) {
            return Set.of();
        }
        String expanded = expandSynonyms(text);
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : expanded.split("[^\\p{IsHan}a-z0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            if (part.codePoints().allMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)) {
                if (part.length() == 1) {
                    tokens.add(part);
                } else {
                    for (int i = 0; i + 1 < part.length(); i++) {
                        String bigram = part.substring(i, i + 2);
                        if (!STOP_BIGRAMS.contains(bigram)) {
                            tokens.add(bigram);
                        }
                    }
                }
            } else {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private static String expandSynonyms(String text) {
        String result = text;
        for (List<String> group : SYNONYM_GROUPS) {
            boolean matched = false;
            for (String term : group) {
                if (text.contains(term)) {
                    matched = true;
                    break;
                }
            }
            if (matched) {
                for (String term : group) {
                    result += " " + term;
                }
            }
        }
        return result;
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return Normalizer.normalize(raw, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
    }

    private static String text(String raw) {
        return raw == null ? "" : raw;
    }
}