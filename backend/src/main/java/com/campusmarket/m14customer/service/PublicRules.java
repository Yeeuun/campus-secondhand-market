package com.campusmarket.m14customer.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Only published Sprint 2 / existing transaction rules belong here. */
@Component
public class PublicRules {
    private static final Map<String, String> RULES;
    static {
        var rules = new LinkedHashMap<String, String>();
        rules.put("rule:meeting", "校园交易采用校内面交。具体交易约定由买卖双方在站内沟通，并以订单快照为准。");
        rules.put("rule:order", "先通过站内咨询卖家建立会话，再提交购买申请。卖家接受后进入待交易，双方确认后订单完成。");
        rules.put("rule:completion", "待交易订单在预约时间满72小时且未完成时按系统规则自动完成。");
        rules.put("rule:credit", "信誉分初始100分，范围0至120分。交易评价、爽约与违规记录按规则影响信誉分，变动可在个人中心查看。低于60分时商品详情和聊天提示核实后再面交。");
        rules.put("rule:report", "可从商品、用户主页或关联订单入口填写举报原因和描述并提交。交易纠纷须关联本人参与的相关订单，处理结果以平台正式流程为准。");
        rules.put("rule:block", "可在对方公开主页或会话窗口拉黑，在个人中心解除。拉黑静默生效；任一方向拉黑均限制新会话、普通消息、新下单及待确认订单接受。历史消息、合法系统通知及公开主页商品浏览保留，已有待交易订单可正常取消或确认完成。");
        RULES = java.util.Collections.unmodifiableMap(rules);
    }
    public Map<String, String> all() { return RULES; }

    /** Only these published topics can be cited by the home assistant. */
    public Map<String, String> matching(String question) {
        var selected = new LinkedHashMap<String, String>();
        add(selected, question, "rule:meeting", "面交|校内交易|见面交易|交易地点");
        add(selected, question, "rule:order", "下单|先聊后买|交易流程|购买流程|接受申请");
        add(selected, question, "rule:completion", "自动完成|72\\s*小时|订单完成|多久完成");
        add(selected, question, "rule:credit", "信誉|信用|信用分");
        add(selected, question, "rule:report", "举报|投诉");
        add(selected, question, "rule:block", "拉黑|屏蔽|黑名单");
        return selected;
    }
    private void add(Map<String, String> selected, String question, String key, String pattern) {
        if (java.util.regex.Pattern.compile(pattern).matcher(question).find()) selected.put(key, RULES.get(key));
    }
}
