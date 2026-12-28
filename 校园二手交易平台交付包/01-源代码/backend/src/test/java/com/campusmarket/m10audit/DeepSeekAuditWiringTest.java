package com.campusmarket.m10audit;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiProperties;
import com.campusmarket.common.ai.AiResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:m10deepseekwiring;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:m01-test-schema.sql"})
@ActiveProfiles({"test", "m10-deepseek"})
class DeepSeekAuditWiringTest {
    @Autowired AuditModel model;
    @Autowired AiProperties properties;
    @MockitoBean AiGateway gateway;

    @Test void selectsIndependentRouteWithoutCallingProvider() throws Exception {
        assertThat(model).isInstanceOf(DeepSeekAuditModel.class);
        assertThat(properties.routes().get("m10")).isEqualTo("m10-deepseek");
        assertThat(properties.models().get("m10-deepseek").thinkingDisabled()).isTrue();
        when(gateway.complete(eq("m10"), any())).thenReturn(new AiResponse("m10-deepseek",
                "{\"riskLevel\":\"low\",\"riskPoints\":\"无\",\"summary\":\"平台内正常沟通\"}"));
        assertThat(model.inspect(AiAuditIntake.Target.conversation, "平台内验货", List.of()).riskLevel()).isEqualTo("low");
    }
}
