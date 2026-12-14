package com.campusmarket.m02item.service;

import com.campusmarket.m02item.support.BizException;
import com.campusmarket.m02item.support.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 图片上传：校验大小、后缀、文件头与可解码性，按月落盘并返回相对 URL。
 * 头像（A）与评价返图（D）在各自实现前可复用本服务。
 */
@Service
public class UploadService implements com.campusmarket.common.UploadStorage {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    private static final long MAX_SIZE = 5L * 1024 * 1024;
    private static final Set<String> USAGES = Set.of("avatar", "item", "review");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final Path root;
    private final Set<String> allowedTypes;

    public UploadService(@Value("${m02.upload-dir:./uploads}") String uploadDir,
                         @Value("${m02.allowed-image-types:jpg,jpeg,png}") String allowedTypes) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        List<String> types = Arrays.stream(allowedTypes.split(","))
                .map(String::trim).map(String::toLowerCase)
                .filter(type -> !type.isEmpty())
                .collect(Collectors.toList());
        this.allowedTypes = new LinkedHashSet<>(types);
    }

    @Override
    public String store(MultipartFile file, String usage) {
        if (usage == null || !USAGES.contains(usage)) {
            throw new BizException(ErrorCode.INVALID_INPUT, "usage 仅支持 avatar / item / review");
        }
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_IMAGE, "请选择图片文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException(ErrorCode.INVALID_IMAGE, "单张图片不得超过 5MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new BizException(ErrorCode.UPLOAD_UNAVAILABLE, "读取上传文件失败，请重试");
        }

        String extension = extensionOf(file.getOriginalFilename());
        if (!allowedTypes.contains(extension)) {
            throw new BizException(ErrorCode.INVALID_IMAGE,
                    "仅支持 " + String.join(" / ", allowedTypes) + " 格式");
        }
        if (!signatureMatches(bytes, extension) || !decodable(bytes)) {
            throw new BizException(ErrorCode.INVALID_IMAGE, "图片已损坏或格式与后缀不符");
        }

        String month = YearMonth.now().format(MONTH);
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        try {
            Path dir = root.resolve(month).normalize();
            if (!dir.startsWith(root)) {
                throw new BizException(ErrorCode.INVALID_IMAGE, "非法文件路径");
            }
            Files.createDirectories(dir);
            if (!Files.isWritable(dir)) {
                throw new BizException(ErrorCode.UPLOAD_UNAVAILABLE, "上传目录不可写");
            }
            Files.write(dir.resolve(filename), bytes);
        } catch (BizException exception) {
            throw exception;
        } catch (IOException exception) {
            log.error("保存上传文件失败", exception);
            throw new BizException(ErrorCode.UPLOAD_UNAVAILABLE, "图片保存失败，请稍后重试");
        }
        return "/uploads/" + month + "/" + filename;
    }

    private String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(index + 1).toLowerCase();
    }

    private boolean signatureMatches(byte[] bytes, String extension) {
        if ("jpg".equals(extension) || "jpeg".equals(extension)) {
            return bytes.length > 3 && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if ("png".equals(extension)) {
            return bytes.length > 8 && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        }
        return false;
    }

    private boolean decodable(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes)) != null;
        } catch (IOException exception) {
            return false;
        }
    }
}
