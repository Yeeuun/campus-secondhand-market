package com.campusmarket.m02item.service;

import com.campusmarket.common.UploadRoot;
import com.campusmarket.common.ai.AiRequest;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * M12 发布辅助的图片读取：只接受平台自己生成的 {@code /uploads/YYYYMM/32位hex.(jpg|jpeg|png)}，
 * 缩小到最长边 1280 后重编码为 JPEG base64 data URI，顺带抹掉原始 EXIF 信息。
 *
 * <p>与 M10 审核图片读取不同，这里对单张图片的任何异常都容忍：跳过该图继续，
 * 全部失败时返回空列表，调用方回退纯文本模式，保证发布辅助始终可用。</p>
 */
@Component
class AssistImageReader {

    private static final Logger log = LoggerFactory.getLogger(AssistImageReader.class);
    private static final Pattern PATH = Pattern.compile("/uploads/[0-9]{6}/[a-f0-9]{32}\\.(?:jpg|jpeg|png)");
    /** V2.10 FR-P2-12-01：卖家上传 1~9 张实拍图，全部可读时一并送模型。 */
    private static final int MAX_IMAGES = 9;
    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 25_000_000L;
    private static final int MAX_EDGE = 1280;
    private static final int MAX_TOTAL_CHARS = 10_000_000;

    private final UploadRoot root;

    AssistImageReader(UploadRoot root) {
        this.root = root;
    }

    /** 把图片 URL 列表转成可发给网关的图片部件；非法、超大或读不出的图片直接跳过。 */
    List<AiRequest.Part> read(List<String> refs) {
        if (refs == null || refs.isEmpty()) {
            return List.of();
        }
        List<AiRequest.Part> parts = new ArrayList<>();
        int totalChars = 0;
        for (String ref : refs) {
            if (parts.size() >= MAX_IMAGES) {
                break;
            }
            if (ref == null) {
                continue;
            }
            String trimmed = ref.trim();
            if (trimmed.isEmpty() || !PATH.matcher(trimmed).matches()) {
                continue;
            }
            try {
                String dataUrl = toDataUrl(trimmed);
                if (dataUrl == null) {
                    continue;
                }
                totalChars += dataUrl.length();
                if (totalChars > MAX_TOTAL_CHARS) {
                    break;
                }
                parts.add(new AiRequest.Image(dataUrl));
            } catch (IOException | RuntimeException failure) {
                log.debug("M12 发布辅助跳过不可用图片 {}: {}", trimmed, failure.getClass().getSimpleName());
            }
        }
        return List.copyOf(parts);
    }

    private String toDataUrl(String ref) throws IOException {
        var base = root.path().toRealPath();
        var file = base.resolve(ref.substring("/uploads/".length())).toRealPath();
        if (!file.startsWith(base) || !Files.isRegularFile(file) || Files.size(file) > MAX_FILE_BYTES) {
            return null;
        }
        try (var input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) {
                return null;
            }
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS) {
                    return null;
                }
                var original = reader.read(0);
                double scale = Math.min(1, (double) MAX_EDGE / Math.max(width, height));
                var image = new BufferedImage(Math.max(1, (int) (width * scale)),
                        Math.max(1, (int) (height * scale)), BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                try {
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics.drawImage(original, 0, 0, image.getWidth(), image.getHeight(), null);
                } finally {
                    graphics.dispose();
                }
                var bytes = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "jpeg", bytes)) {
                    return null;
                }
                return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
            } finally {
                reader.dispose();
            }
        }
    }

    /** 供装配时做缺省保护。 */
    static AssistImageReader orNull(ObjectProvider<AssistImageReader> provider) {
        return provider == null ? null : provider.getIfAvailable();
    }
}