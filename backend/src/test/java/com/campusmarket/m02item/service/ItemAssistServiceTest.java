package com.campusmarket.m02item.service;

import com.campusmarket.common.ai.AiException;
import com.campusmarket.common.ai.AiGateway;
import com.campusmarket.common.ai.AiRequest;
import com.campusmarket.common.ai.AiResponse;
import com.campusmarket.m02item.dto.ItemAssistRequest;
import com.campusmarket.m02item.dto.ItemAssistResponse;
import com.campusmarket.m02item.repository.ItemRepository;
import com.campusmarket.m02item.repository.ItemRepository.PriceStats;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** M12 发布辅助：无模型时本地规则兜底、模型可用时解析结果、失败或输出异常时回退。 */
class ItemAssistServiceTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AiGateway> gatewayProvider(AiGateway gateway) {
        ObjectProvider<AiGateway> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(gateway);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<CategoryQueryPort> categoryProvider(CategoryQueryPort port) {
        ObjectProvider<CategoryQueryPort> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(port);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ItemRepository> itemRepoProvider(ItemRepository repository) {
        ObjectProvider<ItemRepository> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(repository);
        return provider;
    }

    @Test
    @DisplayName("本地参考估价：优先使用同品类同成色已售均价并生成 ±15% 区间")
    void localPriceRangeUsesSameConditionSoldAverage() {
        ItemRepository repository = mock(ItemRepository.class);
        when(repository.findSoldPriceStats(1L, 2)).thenReturn(new PriceStats(3, new BigDecimal("30.00")));
        ItemAssistService service = new ItemAssistService(gatewayProvider(null), categoryProvider(null),
                itemRepoProvider(repository));

        ItemAssistResponse response = service.assist(new ItemAssistRequest(
                "高数教材", "九成新", 2, 1L, java.util.List.of("/uploads/a.jpg")));

        assertEquals(new BigDecimal("25.50"), response.referencePriceMin());
        assertEquals(new BigDecimal("34.50"), response.referencePriceMax());
        assertEquals(3, response.priceSampleCount());
        assertTrue(response.priceBasis().contains("同成色"));
    }

    @Test
    @DisplayName("无历史成交样本时按分类与成色生成参考区间，仍不调用真实 API")
    void localPriceRangeFallsBackToCategoryBase() {
        ItemRepository repository = mock(ItemRepository.class);
        when(repository.findSoldPriceStats(1L, 2)).thenReturn(new PriceStats(0, null));
        when(repository.findSoldPriceStats(1L, null)).thenReturn(new PriceStats(0, null));
        ItemAssistService service = new ItemAssistService(gatewayProvider(null), categoryProvider(null),
                itemRepoProvider(repository));

        ItemAssistResponse response = service.assist(new ItemAssistRequest("高数教材", "九成新", 2, 1L));

        assertEquals(new BigDecimal("15.00"), response.referencePriceMin());
        assertEquals(new BigDecimal("45.00"), response.referencePriceMax());
        assertEquals(0, response.priceSampleCount());
        assertTrue(response.priceBasis().contains("暂无已售样本"));
    }

    @Test
    @DisplayName("未配置 AI 网关：走本地规则，带出成色术语并脱敏联系方式")
    void localFallbackWithoutGateway() {
        ItemAssistService service = new ItemAssistService(gatewayProvider(null), categoryProvider(null));

        ItemAssistResponse response = service.assist(new ItemAssistRequest(
                "高数下册教材", "九成新，加微信 zhangsan88 联系，电话 13800138000", 3, 1L));

        assertEquals("local", response.source());
        assertFalse(response.aiAvailable());
        assertEquals("轻微使用痕迹", response.conditionTerm());
        assertEquals("高数下册教材 轻微使用痕迹", response.titleSuggestion());
        assertTrue(response.titleSuggestion().length() <= 40);
        assertTrue(response.descriptionSuggestion().contains("【成色】轻微使用痕迹："));
        assertTrue(response.descriptionSuggestion().contains("【交易方式】"));
        assertFalse(response.descriptionSuggestion().contains("zhangsan88"));
        assertFalse(response.descriptionSuggestion().contains("13800138000"));
        assertTrue(response.descriptionSuggestion().length() <= 100);
        assertFalse(response.tips().isEmpty());
        assertTrue(response.tips().size() <= 4);
    }

    @Test
    @DisplayName("标题已包含成色词时不重复追加，空标题返回空建议并给出提示")
    void localTitleRules() {
        ItemAssistService service = new ItemAssistService(gatewayProvider(null), categoryProvider(null));

        ItemAssistResponse withTerm = service.assist(new ItemAssistRequest("台灯 几乎全新", null, 2, null));
        assertEquals("台灯 几乎全新", withTerm.titleSuggestion());
        assertTrue(withTerm.descriptionSuggestion().contains("几乎全新"));

        ItemAssistResponse blank = service.assist(new ItemAssistRequest("  ", null, null, null));
        assertEquals("", blank.titleSuggestion());
        assertEquals("", blank.conditionTerm());
        assertTrue(blank.descriptionSuggestion().contains("【待补充"));
        assertTrue(blank.descriptionSuggestion().length() <= 100);
        assertTrue(blank.tips().stream().anyMatch(t -> t.contains("先填写物品名称")));
        assertTrue(blank.tips().stream().anyMatch(t -> t.contains("选择成色")));
    }

    @Test
    @DisplayName("入参为空对象时也不报错")
    void nullAndEmptyRequestSafe() {
        ItemAssistService service = new ItemAssistService(gatewayProvider(null), categoryProvider(null));

        ItemAssistResponse nullRequest = service.assist(null);
        assertNotNull(nullRequest);
        assertEquals("local", nullRequest.source());
        assertEquals("", nullRequest.titleSuggestion());

        ItemAssistResponse empty = service.assist(new ItemAssistRequest(null, null, null, null));
        assertEquals("local", empty.source());
        assertEquals("", empty.titleSuggestion());
    }

    @Test
    @DisplayName("AI 网关可用：解析带围栏 JSON，发出的文本已脱敏且不超过长度限制")
    void aiResponseParsedAndPromptRedacted() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        String fenced = "```json\n{\"titleSuggestion\":\"高数下册 同济第七版 轻微使用痕迹\","
                + "\"descriptionSuggestion\":\"教材九成新，无缺页。\\n【瑕疵】无明显瑕疵\","
                + "\"tips\":[\"可写上课本版本\",\"面交时当面验货\",\"别留联系方式\",\"第四条\",\"第五条\"]}\n```";
        when(gateway.complete(eq("m12"), any(AiRequest.class))).thenReturn(new AiResponse("mock-model", fenced));
        CategoryQueryPort categories = mock(CategoryQueryPort.class);
        when(categories.findName(7L)).thenReturn("教材书籍");

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(categories));
        ItemAssistResponse response = service.assist(new ItemAssistRequest(
                "高数下册", "加微信 zhangsan88，电话 13800138000", 3, 7L));

        assertEquals("ai", response.source());
        assertTrue(response.aiAvailable());
        assertEquals("轻微使用痕迹", response.conditionTerm());
        assertEquals("高数下册 同济第七版 轻微使用痕迹", response.titleSuggestion());
        assertTrue(response.descriptionSuggestion().contains("无缺页"));
        assertEquals(4, response.tips().size());

        ArgumentCaptor<AiRequest> captor = ArgumentCaptor.forClass(AiRequest.class);
        verify(gateway).complete(eq("m12"), captor.capture());
        String promptText = captor.getValue().messages().stream()
                .flatMap(message -> message.parts().stream())
                .map(part -> ((AiRequest.Text) part).value())
                .reduce("", (a, b) -> a + "\n" + b);
        assertFalse(promptText.contains("zhangsan88"));
        assertFalse(promptText.contains("13800138000"));
        assertTrue(promptText.contains("教材书籍"));
    }

    @Test
    @DisplayName("网关配置可用但调用抛异常：回退本地规则，aiAvailable 仍为 true")
    void aiFailureFallsBackToLocal() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m12"), any(AiRequest.class)))
                .thenThrow(new AiException(AiException.Code.TIMEOUT));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null));
        ItemAssistResponse response = service.assist(new ItemAssistRequest("台灯", "正常使用", 2, null));

        assertEquals("local", response.source());
        assertTrue(response.aiAvailable());
        assertEquals(ItemAssistService.BUSY_NOTICE, response.notice());
        assertEquals("台灯 几乎全新", response.titleSuggestion());
        assertTrue(response.descriptionSuggestion().contains("几乎全新"));
    }

    @Test
    @DisplayName("网关返回非法输出或空字段：回退本地规则")
    void aiInvalidOutputFallsBack() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m12"), any(AiRequest.class)))
                .thenReturn(new AiResponse("mock-model", "抱歉，我无法生成建议"))
                .thenReturn(new AiResponse("mock-model", "{\"titleSuggestion\":\"\",\"descriptionSuggestion\":\"\"}"));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null));

        ItemAssistResponse plainText = service.assist(new ItemAssistRequest("耳机", "", 1, null));
        ItemAssistResponse emptyFields = service.assist(new ItemAssistRequest("耳机", "", 1, null));

        assertEquals("local", plainText.source());
        assertEquals(ItemAssistService.BUSY_NOTICE, plainText.notice());
        assertEquals("local", emptyFields.source());
        assertEquals(ItemAssistService.BUSY_NOTICE, emptyFields.notice());
    }

    @Test
    @DisplayName("网关未配置（UNCONFIGURED）：不调用模型，直接本地规则")
    void unconfiguredGatewayNotCalled() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.UNCONFIGURED);

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null));
        ItemAssistResponse response = service.assist(new ItemAssistRequest("耳机", null, 4, null));

        assertEquals("local", response.source());
        assertFalse(response.aiAvailable());
        assertEquals("明显使用痕迹", response.conditionTerm());
        verify(gateway, never()).complete(any(), any());
    }

    @Test
    @DisplayName("FR-P2-12-01：上传 9 张图时 9 张全部送入模型（不再限制 3 张）")
    void allNineUploadedImagesAreSent() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("assist-upload-nine");
        java.nio.file.Path monthDir = java.nio.file.Files.createDirectories(root.resolve("202612"));
        var image = new java.awt.image.BufferedImage(32, 24, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.List<String> refs = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            String hex = String.format("%032x", i + 1);
            javax.imageio.ImageIO.write(image, "png", monthDir.resolve(hex + ".png").toFile());
            refs.add("/uploads/202612/" + hex + ".png");
        }

        AssistImageReader reader = new AssistImageReader(new com.campusmarket.common.UploadRoot(root.toString()));
        ObjectProvider<AssistImageReader> imageReaderProvider = mock(ObjectProvider.class);
        when(imageReaderProvider.getIfAvailable()).thenReturn(reader);

        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m12"), any(AiRequest.class))).thenReturn(new AiResponse("mock-model",
                "{\"titleSuggestion\":\"显示器 几乎全新\",\"descriptionSuggestion\":\"可见边框无划痕\"}"));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null),
                itemRepoProvider(mock(ItemRepository.class)), imageReaderProvider);
        ItemAssistResponse response = service.assist(new ItemAssistRequest("显示器", "几乎全新", 2, null, refs));

        assertEquals("ai", response.source());
        ArgumentCaptor<AiRequest> captor = ArgumentCaptor.forClass(AiRequest.class);
        verify(gateway).complete(eq("m12"), captor.capture());
        long sent = captor.getValue().messages().stream()
                .flatMap(message -> message.parts().stream())
                .filter(part -> part instanceof AiRequest.Image)
                .count();
        assertEquals(9, sent);
    }

    @Test
    @DisplayName("上传超过 9 张时只取前 9 张，避免绕过发布页的图片上限")
    void imagesBeyondNineAreCapped() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("assist-upload-ten");
        java.nio.file.Path monthDir = java.nio.file.Files.createDirectories(root.resolve("202612"));
        var image = new java.awt.image.BufferedImage(32, 24, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.List<String> refs = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String hex = String.format("%032x", i + 1);
            javax.imageio.ImageIO.write(image, "png", monthDir.resolve(hex + ".png").toFile());
            refs.add("/uploads/202612/" + hex + ".png");
        }

        AssistImageReader reader = new AssistImageReader(new com.campusmarket.common.UploadRoot(root.toString()));
        assertEquals(9, reader.read(refs).size());
    }

    @Test
    @DisplayName("BR-P2-12-01：模型超时回退本地规则并提示“AI 助手暂忙，请手动填写”，不抛出异常")
    void modelTimeoutFallsBackWithBusyNotice() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m12"), any(AiRequest.class)))
                .thenThrow(new AiException(AiException.Code.TIMEOUT));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null));
        ItemAssistResponse response = service.assist(new ItemAssistRequest("耳机", "功能正常", 2, null));

        assertEquals("local", response.source());
        assertEquals(ItemAssistService.BUSY_NOTICE, response.notice());
        assertTrue(response.descriptionSuggestion().length() <= 100);
        assertNotNull(response.referencePriceMin());
    }

    @Test
    @DisplayName("FR-P2-12-01：已上传图片被读成 JPEG data URI 一起送进模型")
    void aiRequestCarriesUploadedImages() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("assist-upload");
        java.nio.file.Path monthDir = java.nio.file.Files.createDirectories(root.resolve("202612"));
        String hex = "0123456789abcdef0123456789abcdef";
        var image = new java.awt.image.BufferedImage(40, 30, java.awt.image.BufferedImage.TYPE_INT_RGB);
        javax.imageio.ImageIO.write(image, "png", monthDir.resolve(hex + ".png").toFile());

        AssistImageReader reader = new AssistImageReader(new com.campusmarket.common.UploadRoot(root.toString()));
        ObjectProvider<AssistImageReader> imageReaderProvider = mock(ObjectProvider.class);
        when(imageReaderProvider.getIfAvailable()).thenReturn(reader);

        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        when(gateway.complete(eq("m12"), any(AiRequest.class))).thenReturn(new AiResponse("mock-model",
                "{\"titleSuggestion\":\"高数教材 轻微使用痕迹\",\"descriptionSuggestion\":\"可见封面有折角\"}"));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null),
                itemRepoProvider(mock(ItemRepository.class)), imageReaderProvider);
        ItemAssistResponse response = service.assist(new ItemAssistRequest("高数教材", "有折角", 3, null,
                java.util.List.of("/uploads/202612/" + hex + ".png", "/uploads/../../etc/passwd",
                        "/uploads/202612/ffffffffffffffffffffffffffffffff.jpg")));

        assertEquals("ai", response.source());
        ArgumentCaptor<AiRequest> captor = ArgumentCaptor.forClass(AiRequest.class);
        verify(gateway).complete(eq("m12"), captor.capture());
        var images = captor.getValue().messages().stream()
                .flatMap(message -> message.parts().stream())
                .filter(part -> part instanceof AiRequest.Image)
                .map(part -> ((AiRequest.Image) part).url())
                .toList();
        // 只发送路径合法且真实存在的图片，越权路径与不存在的文件被静默跳过
        assertEquals(1, images.size());
        assertTrue(images.get(0).startsWith("data:image/jpeg;base64,"));
    }

    @Test
    @DisplayName("图片全部不可用：不调用模型，回退本地规则并提示“AI 助手暂忙，请手动填写”")
    void invalidImagesDegradeToTextOnly() {
        AssistImageReader reader = new AssistImageReader(
                new com.campusmarket.common.UploadRoot("target/not-exist-upload"));
        ObjectProvider<AssistImageReader> imageReaderProvider = mock(ObjectProvider.class);
        when(imageReaderProvider.getIfAvailable()).thenReturn(reader);

        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null),
                itemRepoProvider(mock(ItemRepository.class)), imageReaderProvider);
        ItemAssistResponse response = service.assist(new ItemAssistRequest("耳机", "正常", 2, null,
                java.util.List.of("/uploads/202612/0123456789abcdef0123456789abcdef.png")));

        assertEquals("local", response.source());
        assertEquals(ItemAssistService.BUSY_NOTICE, response.notice());
        // 图片识别失败时不能用纯文本结果冒充看图结果，也不该再发一次模型请求
        verify(gateway, never()).complete(any(), any());
        assertTrue(response.descriptionSuggestion().length() <= 100);
    }

    @Test
    @DisplayName("模型返回超长文案：标题截到 40 字、描述草稿截到 100 字")
    void overlongModelOutputIsTruncated() {
        AiGateway gateway = mock(AiGateway.class);
        when(gateway.availability("m12")).thenReturn(AiGateway.Availability.AVAILABLE);
        String longTitle = "高数下册教材".repeat(10);
        String longDescription = "教材九成新无缺页可面交验货".repeat(30);
        String payload = "{\"titleSuggestion\":\"" + longTitle + "\",\"descriptionSuggestion\":\""
                + longDescription + "\",\"tips\":[\"当面验货\"]}";
        when(gateway.complete(eq("m12"), any(AiRequest.class))).thenReturn(new AiResponse("mock-model", payload));

        ItemAssistService service = new ItemAssistService(gatewayProvider(gateway), categoryProvider(null));
        ItemAssistResponse response = service.assist(new ItemAssistRequest("高数下册", "九成新", 3, null));

        assertEquals("ai", response.source());
        assertTrue(response.titleSuggestion().length() <= 40);
        assertTrue(response.descriptionSuggestion().length() <= 100);
        // 模型正常返回、仅文案超长时属于可用的 AI 结果，不提示“暂忙”
        assertNull(response.notice());
        assertEquals("ai", response.source());
    }
}