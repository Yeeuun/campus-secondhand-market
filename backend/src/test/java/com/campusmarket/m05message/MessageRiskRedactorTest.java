package com.campusmarket.m05message;

import com.campusmarket.m05message.service.MessageRiskEvent;
import com.campusmarket.m05message.service.MessageRiskRedactor;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class MessageRiskRedactorTest {
    @Test void removesKnownIdentifiersAndCredentials() {
        String result = new MessageRiskRedactor().redact(
                "张三 a@example.edu.cn 13800138000 微信 abc_123\nAuthorization: Bearer secret-value\n密码：secret2",
                List.of("张三"));
        assertThat(result).doesNotContain("张三", "a@example", "13800138000", "abc_123", "secret-value", "secret2");
    }
    @Test void keysAreStableAndFitM10Contract() {
        assertThat(MessageRiskEvent.sourceKey(Long.MAX_VALUE, Long.MAX_VALUE)).hasSizeLessThanOrEqualTo(80);
        assertThat(MessageRiskEvent.sourceKey(12, 34)).isEqualTo("m05:12:34");
        assertThatThrownBy(() -> MessageRiskEvent.sourceKey(0, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
