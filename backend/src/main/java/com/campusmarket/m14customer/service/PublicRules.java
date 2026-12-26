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
        rules.put("rule:meeting", "校园交易采用校内面交。提交购买申请时必须填写预约时间和地点，双方按订单中的预约面交。");
        rules.put("rule:order", "先通过站内咨询卖家建立会话，再对可售商品提交购买申请，申请时必须填写预约时间和地点。账号须正常，双方无拉黑关系。提交申请后为待确认；卖家接受后直接进入待交易，无需再次确认，双方按已有预约校内面交。双方确认完成或满足自动完成条件后进入已完成。买卖双方可取消待确认或待交易订单。待交易取消时，已售商品符合恢复条件才恢复在售，已下架商品不恢复。");
        rules.put("rule:completion", "仅待交易订单在预约时间满72小时仍未完成时，由系统定时检查并自动完成；处理可能有短暂延迟。完成后双方各可评价一次，通常在完成后7天内提交；逾期未评由系统补默认好评。");
        rules.put("rule:credit", "信誉初始100分，范围0至120分。评价好评加2分、中评不变、差评扣5分，系统默认好评加1分。举报成立按类别扣分：恶意爽约10分、站外诈骗20分，其余违规类别10分。驳回不扣分，同一主举报或评价不重复计分；隐藏恶意评价后重算信誉。变动可在个人中心查看，低于60分时商品详情和聊天提示核实后再面交。");
        rules.put("rule:report", "可从商品、用户主页或关联订单入口举报。交易纠纷和恶意爽约须关联本人参与的相关订单。管理员裁决成立才按类别扣分，驳回不扣分；24小时内同一举报人对同一对象的重复举报合并处理。结果以平台正式裁决为准。");
        rules.put("rule:block", "可在对方公开主页或会话窗口拉黑，在个人中心解除自己设置的拉黑。双方互相拉黑时须各自解除。拉黑静默生效；任一方向拉黑均限制新会话、普通消息、新下单及待确认订单接受。历史消息、合法系统通知及公开主页商品浏览保留，已有待交易订单可正常取消或确认完成。");
        rules.put("rule:privacy", "举报通过平台入口提交，相关信息由平台按权限处理。请勿公开或索取他人的手机号、联系方式和私信。");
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
