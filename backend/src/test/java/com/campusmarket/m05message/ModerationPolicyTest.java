package com.campusmarket.m05message;

import com.campusmarket.m05message.service.ContactPolicy;
import com.campusmarket.m05message.service.M05Exception;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ModerationPolicyTest {
    final ContactPolicy policy=new ContactPolicy(new ObjectMapper());
    @Test void hardRulesAreNormalizedAndOriginalIsPreserved() {
        for(String text:new String[]{"１ ３ ８ ０ ０ １ ３ ８ ０ ０ ０","h t t p s : / /example.com","www.example.cn","example.org","傻 逼","代 考","裸 聊","刷 信 誉","微信 13800138000"})
            assertThatThrownBy(()->policy.validate(text)).isInstanceOfSatisfying(M05Exception.class,e->assertThat(e.code()).isEqualTo("CONTACT_BLOCKED"));
        String original="  价格 120.50 元，明天 18:30  ";assertThat(policy.validate(original)).isEqualTo(original);
    }
    @Test void sexualSolicitationAndSuggestionsUseContextAndHardRulesWin() {
        for (String text : new String[]{"一起约炮", "约 炮 吗", "约炮", "要不要一起做爱", "想跟你做爱", "给我裸照", "求一张裸体照", "想看你的私密裸照"}) {
            assertThat(policy.assess(text).hardBlocked()).as(text).isTrue();
            assertThatThrownBy(() -> policy.validate(text)).isInstanceOf(M05Exception.class);
        }
        for (String text : new String[]{"搞黄吗", "搞 黄 吗", "搞黄色", "开房吗", "今晚开 房 吗", "一起开房", "想跟你睡", "求性感照", "想和你睡", "要不要约Ｐ"}) {
            assertThat(policy.assess(text).softRisk()).isTrue();
            assertThat(policy.assess(text).hardBlocked()).isFalse();
            assertThat(policy.validate(text)).isEqualTo(text);
        }
        assertThatThrownBy(() -> policy.validate("搞黄吗 裸聊")).isInstanceOf(M05Exception.class);
        assertThat(policy.assess("交易搞黄了").hardBlocked()).isFalse();
        assertThat(policy.assess("交易搞黄了").softRisk()).isFalse();
        for (String text : new String[]{"黄色连衣裙，成人均可穿", "性教育教材，九成新", "约个时间当面交易", "黄色裸眼 3D 海报", "睡觉用的枕头", "开房间放书", "酒店可以开房吗", "出差一起开房报销", "民宿开房需要身份证吗"}) {
            assertThat(policy.assess(text).hardBlocked()).as(text).isFalse();
            assertThat(policy.assess(text).softRisk()).as(text).isFalse();
        }
    }
    @Test void softWarningsDoNotBlock() {
        for(String text:new String[]{"微信","ＱＱ","wx","加我","押金","先款"}) { assertThat(policy.assess(text).softRisk()).isTrue(); assertThat(policy.validate(text)).isEqualTo(text); }
        for(String text:new String[]{"价格 120.50 元，明天 18:30","型号 123456，2 件","iPhone 15 256GB"}) { assertThat(policy.assess(text).hardBlocked()).isFalse();assertThat(policy.assess(text).softRisk()).isFalse(); }
    }
}
