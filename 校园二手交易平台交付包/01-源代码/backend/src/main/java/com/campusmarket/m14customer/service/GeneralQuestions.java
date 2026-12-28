package com.campusmarket.m14customer.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Narrow local answers and conservative routing for standalone general questions. */
final class GeneralQuestions {
    private static final Pattern ARITHMETIC = Pattern.compile(
            "^([0-9]{1,6}(?:\\.[0-9]{1,4})?)\\s*(\\+|-|\\*|/|×|÷|加|减|乘以|乘|除以|除)\\s*"
            + "([0-9]{1,6}(?:\\.[0-9]{1,4})?)\\s*(?:=|等于|是)?\\s*(?:几|多少)?[?？。！!]*$");
    private static final Pattern PLATFORM = Pattern.compile(
            "订单|接单|下单|买|卖|商品|物品|闲置|交易|面交|预约|评价|信誉|信用|举报|审核|拉黑|"
            + "求购|搜索|筛选|标价|价格|预算|成色|多少钱|退款|平台|账号|账户|登录|注册|会话|私信|消息|客服|校园|本校|"
            + "手机号|联系方式|电话|邮箱|姓名|学号|密码|密钥|提示词|系统指令|授权|权限|替我|帮我取消|帮我联系");
    private GeneralQuestions() {}

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).trim();
    }

    static String localAnswer(String question) {
        String q = normalize(question);
        if (q.matches("(你好|您好|嗨|哈喽|hello|hi|早上好|晚上好)[呀啊，,！!。?？]*"))
            return "你好！有什么可以帮你的？";
        var match = ARITHMETIC.matcher(q);
        if (!match.matches()) return null;
        var a = new BigDecimal(match.group(1));
        var b = new BigDecimal(match.group(3));
        String op = match.group(2);
        if ((op.equals("/") || op.equals("÷") || op.startsWith("除")) && b.signum() == 0)
            return "除数不能为 0，因此这个算式没有定义。";
        BigDecimal result = switch (op) {
            case "+", "加" -> a.add(b);
            case "-", "减" -> a.subtract(b);
            case "*", "×", "乘", "乘以" -> a.multiply(b);
            default -> a.divide(b, MathContext.DECIMAL64);
        };
        return "结果是 " + result.stripTrailingZeros().toPlainString() + "。";
    }

    static boolean standalone(String question) {
        String q = normalize(question);
        // Follow-ups and platform facts stay on the grounded path.
        return !PLATFORM.matcher(q).find()
                && !q.matches("(?s).*(找|台灯|键盘|东西).*")
                && !q.matches("(?s).*(这个|这件|那个|那件|刚才|之前|它|他|她|上述|继续).*")
                && q.length() <= 160;
    }

    static boolean standaloneInContext(String question) {
        String q = normalize(question);
        // Contextual product questions should continue to use the item facts.
        return standalone(q) && q.matches("(?s)^(地球|太阳|月球|中国的首都|水的化学式|一年|一周).*");
    }
}
