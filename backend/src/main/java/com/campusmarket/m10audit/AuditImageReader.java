package com.campusmarket.m10audit;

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
import org.springframework.stereotype.Component;

/** Reads only generated upload paths. Re-encoding removes file metadata. */
@Component
class AuditImageReader {
    private static final Pattern PATH = Pattern.compile("/uploads/[0-9]{6}/[a-f0-9]{32}\\.(?:jpg|jpeg|png)");
    private final UploadRoot root;

    AuditImageReader(UploadRoot root) { this.root = root; }

    List<AiRequest.Part> read(List<String> refs) {
        if (refs.size() > 9) throw new IllegalArgumentException("Too many audit images");
        var parts = new ArrayList<AiRequest.Part>();
        int total = 0;
        for (String ref : refs) {
            if (ref == null || !PATH.matcher(ref).matches()) throw new IllegalArgumentException("Invalid audit image");
            try {
                var base = root.path().toRealPath();
                var file = base.resolve(ref.substring("/uploads/".length())).toRealPath();
                if (!file.startsWith(base) || !Files.isRegularFile(file) || Files.size(file) > 5L * 1024 * 1024)
                    throw new IOException("Invalid upload");
                try (var input = ImageIO.createImageInputStream(file.toFile())) {
                    if (input == null) throw new IOException("Unreadable image");
                    var readers = ImageIO.getImageReaders(input);
                    if (!readers.hasNext()) throw new IOException("Unsupported image");
                    var reader = readers.next();
                    try {
                        reader.setInput(input, true, true);
                        int width = reader.getWidth(0), height = reader.getHeight(0);
                        if (width < 1 || height < 1 || (long) width * height > 25_000_000)
                            throw new IOException("Image dimensions");
                        var original = reader.read(0);
                        double scale = Math.min(1, 1280.0 / Math.max(width, height));
                        var image = new BufferedImage(Math.max(1, (int) (width * scale)),
                                Math.max(1, (int) (height * scale)), BufferedImage.TYPE_INT_RGB);
                        var graphics = image.createGraphics();
                        try {
                            graphics.setColor(Color.WHITE);
                            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                            graphics.drawImage(original, 0, 0, image.getWidth(), image.getHeight(), null);
                        } finally { graphics.dispose(); }
                        var bytes = new ByteArrayOutputStream();
                        if (!ImageIO.write(image, "jpeg", bytes)) throw new IOException("Image encoding");
                        String url = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
                        total += url.length();
                        if (total > 10_000_000) throw new IOException("Image payload too large");
                        parts.add(new AiRequest.Image(url));
                    } finally { reader.dispose(); }
                }
            } catch (IOException error) {
                throw new IllegalArgumentException("Audit image unavailable");
            }
        }
        return List.copyOf(parts);
    }
}
