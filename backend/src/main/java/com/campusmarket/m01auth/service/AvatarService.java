package com.campusmarket.m01auth.service;

import com.campusmarket.m01auth.config.M01Properties;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AvatarService {
    public static final long MAX_BYTES=2*1024*1024;
    private final Path root;
    public AvatarService(M01Properties properties) { root=Path.of(properties.uploadDir()).toAbsolutePath().normalize(); }
    public Path root() { return root; }
    public String upload(long owner,MultipartFile file,String usage) {
        if (!"avatar".equals(usage)) throw new M01Exception(400,"USAGE_NOT_SUPPORTED","本实现仅支持 avatar 用途");
        if(file.isEmpty() || file.getSize()>MAX_BYTES) throw M01Exception.invalid("头像须为不超过 2 MiB 的 JPEG 或 PNG");
        String name=Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        String format=name.endsWith(".png")?"png":name.endsWith(".jpg")||name.endsWith(".jpeg")?"jpeg":"";
        if(format.isEmpty() || !("image/"+format).equals(file.getContentType())) throw invalidImage();
        BufferedImage image;
        try (InputStream stream=file.getInputStream(); ImageInputStream input=ImageIO.createImageInputStream(stream)) {
            if(input==null) throw invalidImage();
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext()) throw invalidImage();
            ImageReader reader=readers.next();
            try {
                reader.setInput(input,true,true);
                if(!format.equalsIgnoreCase(reader.getFormatName()) || reader.getWidth(0)>4096 || reader.getHeight(0)>4096
                        || (long)reader.getWidth(0)*reader.getHeight(0)>16_000_000) throw invalidImage();
                image=reader.read(0);
                if(image==null) throw invalidImage();
            } finally { reader.dispose(); }
        } catch (IOException | IllegalArgumentException failure) { throw invalidImage(); }
        String filename=UUID.randomUUID()+("png".equals(format)?".png":".jpg");
        Path directory=root.resolve("avatars").resolve(Long.toString(owner));
        Path destination=directory.resolve(filename);
        try {
            Files.createDirectories(directory);
            // Decode and re-encode: never serve the original uploaded bytes or metadata.
            if(!ImageIO.write(image,format,destination.toFile())) throw new IOException("Encoder unavailable");
        } catch (IOException failure) {
            try { Files.deleteIfExists(destination); } catch (IOException ignored) { }
            throw new M01Exception(503,"UPLOAD_UNAVAILABLE","图片存储暂不可用");
        }
        return "/uploads/avatars/"+owner+"/"+filename;
    }
    public void requireOwned(long owner,String url) {
        if(url==null) return; // Explicit null clears the avatar.
        String prefix="/uploads/avatars/"+owner+"/";
        if(!url.startsWith(prefix)) throw new M01Exception(403,"FORBIDDEN","只能使用本人上传的头像");
        String name=url.substring(prefix.length());
        if(!name.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.(?:jpg|png)")) throw M01Exception.invalid("头像路径不合法");
        Path file=root.resolve("avatars").resolve(Long.toString(owner)).resolve(name);
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) throw M01Exception.invalid("头像文件不存在");
    }
    private M01Exception invalidImage() { return new M01Exception(400,"INVALID_IMAGE","图片格式不匹配、损坏或尺寸过大"); }
}
