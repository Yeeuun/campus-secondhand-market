package com.campusmarket.m10audit;

import com.campusmarket.common.UploadRoot;
import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m05message.service.MessageRiskRedactor;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DeepSeekAuditModelTest {
    @TempDir Path temp;
    final AiGateway gateway = mock(AiGateway.class);
    DeepSeekAuditModel model() {
        return new DeepSeekAuditModel(gateway, new ObjectMapper(), new MessageRiskRedactor(),
                new AuditImageReader(new UploadRoot(temp.toString())));
    }

    @Test void usesSeparateRouteAndRedactsBeforeSendingAndStoring() {
        when(gateway.complete(eq("m10"), any())).thenReturn(new AiResponse("m10-deepseek",
                "{\"riskLevel\":\"high\",\"riskPoints\":\"站外付款\",\"summary\":\"联系 test@example.edu.cn\"}"));
        var result = model().inspect(AiAuditIntake.Target.conversation,
                "私聊 test@example.edu.cn 13800138000 password:secret123 我叫张三", List.of());
        assertThat(result.riskLevel()).isEqualTo("high");
        assertThat(result.suggestion()).isEqualTo("review_conversation");
        assertThat(result.summary()).doesNotContain("test@example.edu.cn");
        var request = ArgumentCaptor.forClass(AiRequest.class);
        verify(gateway).complete(eq("m10"), request.capture());
        var user = (AiRequest.Text) request.getValue().messages().get(1).parts().get(0);
        assertThat(request.getValue().jsonOutput()).isTrue();
        assertThat(user.value()).doesNotContain("test@example.edu.cn", "13800138000", "secret123", "张三");
    }

    @Test void acceptsStructuredRiskPointsArray() throws Exception {
        when(gateway.complete(eq("m10"), any())).thenReturn(new AiResponse("m10-deepseek",
                "{\"riskLevel\":\"HIGH\",\"riskPoints\":[\"站外付款\",\"提前索款\"],\"summary\":\"存在交易风险\"}"));
        var result = model().inspect(AiAuditIntake.Target.conversation, "私聊", List.of());
        assertThat(result.riskLevel()).isEqualTo("high");
        assertThat(result.riskPoints()).isEqualTo("站外付款、提前索款");
    }

    @Test void rejectsMalformedOrUnboundedResults() {
        for (String response : List.of("not json", "{}", "{\"riskLevel\":\"critical\"}",
                "{\"riskLevel\":\"low\",\"riskPoints\":\"无\",\"summary\":\"正常\"} trailing")) {
            when(gateway.complete(eq("m10"), any())).thenReturn(new AiResponse("m10-deepseek", response));
            assertThatThrownBy(() -> model().inspect(AiAuditIntake.Target.item, "商品", List.of()))
                    .isInstanceOf(AiException.class);
        }
    }

    @Test void readsOnlyGeneratedUploadsAndStripsMetadata() throws Exception {
        String name = "0123456789abcdef0123456789abcdef.png";
        Path dir = Files.createDirectories(temp.resolve("202612"));
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", dir.resolve(name).toFile());
        var reader = new AuditImageReader(new UploadRoot(temp.toString()));
        var image = (AiRequest.Image) reader.read(List.of("/uploads/202612/" + name)).get(0);
        assertThat(image.url()).startsWith("data:image/jpeg;base64,");
        for (String ref : List.of("https://example.com/a.png", "/uploads/../secret",
                "/uploads/202612/" + name + "?token=secret")) {
            assertThatThrownBy(() -> reader.read(List.of(ref))).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void gatewayFailurePropagatesForIntakeDegradation() {
        when(gateway.complete(eq("m10"), any())).thenThrow(new AiException(AiException.Code.TIMEOUT));
        assertThatThrownBy(() -> model().inspect(AiAuditIntake.Target.conversation, "私聊", List.of()))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.code()).isEqualTo(AiException.Code.TIMEOUT));
    }
}
