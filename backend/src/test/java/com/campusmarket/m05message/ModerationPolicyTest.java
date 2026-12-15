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
    @Test void softWarningsDoNotBlock() {
        for(String text:new String[]{"微信","ＱＱ","wx","加我","押金","先款"}) { assertThat(policy.assess(text).softRisk()).isTrue(); assertThat(policy.validate(text)).isEqualTo(text); }
        for(String text:new String[]{"价格 120.50 元，明天 18:30","型号 123456，2 件","iPhone 15 256GB"}) { assertThat(policy.assess(text).hardBlocked()).isFalse();assertThat(policy.assess(text).softRisk()).isFalse(); }
    }
}
