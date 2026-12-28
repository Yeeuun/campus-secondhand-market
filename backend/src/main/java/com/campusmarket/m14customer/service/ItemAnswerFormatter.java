package com.campusmarket.m14customer.service;

import java.util.Map;
import java.util.StringJoiner;

/** Render only requested, server-verified item facts. Unknown intent requires human confirmation. */
final class ItemAnswerFormatter {
    private ItemAnswerFormatter() {}
    static String format(String question, Map<String, Object> fields) {
        String q = question.toLowerCase(java.util.Locale.ROOT);
        if (q.matches("(?s).*(便宜|砍价|议价|优惠|最低|包邮|保证|承诺).*")) return "";
        var answer = new StringJoiner("");
        if (q.matches("(?s).*(多少钱|价格|售价|标价|几元|多少元).*")) {
            String price = value(fields, "price");
            if (!price.isEmpty()) answer.add("这件商品的标价为 ¥" + price + "。");
        }
        if (q.matches("(?s).*(成色|几成新|新旧|使用痕迹|全新|几成).*")) {
            String condition = switch (value(fields, "condition")) {
                case "1" -> "全新";
                case "2" -> "几乎全新";
                case "3" -> "轻微使用痕迹";
                case "4" -> "明显使用痕迹";
                default -> "";
            };
            if (!condition.isEmpty()) answer.add("卖家标注的成色为" + condition + "。");
        }
        if (q.matches("(?s).*(在售|卖出|售出|下架|状态|还在吗).*")) {
            String status = switch (value(fields, "status")) {
                case "on_sale" -> "在售";
                case "sold" -> "已售";
                case "off_shelf" -> "已下架";
                default -> "";
            };
            if (!status.isEmpty()) answer.add("商品目前" + status + "。");
        }
        if (q.matches("(?s).*(商品名称|叫什么|商品标题|名称是什么).*")) {
            String title = value(fields, "title");
            if (!title.isEmpty()) answer.add("商品名称为“" + title + "”。");
        }
        if (q.matches("(?s).*(商品描述|商品介绍|描述写|卖家怎么描述|介绍一下).*")) {
            String description = value(fields, "description");
            if (!description.isEmpty() && !description.contains("[已过滤]"))
                answer.add("卖家描述为“" + description + "”。");
        }
        return answer.toString();
    }
    private static String value(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        return value == null ? "" : value.toString();
    }
}
