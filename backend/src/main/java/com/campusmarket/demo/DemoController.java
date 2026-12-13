package com.campusmarket.demo;

import com.campusmarket.common.BusinessException;
import com.campusmarket.common.Validation;
import com.campusmarket.common.ApiResponse;
import com.campusmarket.m06review.service.ReviewService;
import com.campusmarket.common.security.ActorPort;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.time.Clock;
import java.time.LocalDateTime;

/** Local demonstration only. Never enable demo alongside production/integration. */
@RestController @Profile("demo")
public class DemoController {
    private final JdbcTemplate jdbc;
    private final ActorPort actors;
    private final String userKey,csrfKey;
    private final ReviewService reviews;
    private final Clock clock;
    private final Path directory=Path.of(".runtime/uploads").toAbsolutePath().normalize();
    public DemoController(JdbcTemplate jdbc,ActorPort actors,@Value("${d.session-user-key:userId}") String userKey,@Value("${d.csrf-session-key:csrfToken}") String csrfKey,ReviewService reviews,Clock clock) {this.jdbc=jdbc;this.actors=actors;this.userKey=userKey;this.csrfKey=csrfKey;this.reviews=reviews;this.clock=clock;}
    public record DemoOrder(long orderId,String label,boolean canReview) {}
    @GetMapping("/demo/orders")
    ApiResponse<List<DemoOrder>> orders(HttpServletRequest req) {
        long actor=actors.requireUser(req);
        var ids=jdbc.queryForList("SELECT id FROM trade_order WHERE buyer_id=? OR seller_id=? ORDER BY id DESC LIMIT 100",Long.class,actor,actor);
        return ApiResponse.ok(ids.stream().map(id->{
            var e=reviews.eligibility(actor,id);
            String label=switch(e.reason()) {
                case "AVAILABLE"->"已完成，可以评价";
                case "REVIEW_EXISTS"->"已评价，不可重复提交";
                case "REVIEW_EXPIRED"->"已超过7天";
                default->"待交易，暂不可评价";
            };
            return new DemoOrder(id,"#"+id+" · "+label,e.canReview());
        }).toList());
    }
    @PostMapping("/demo/orders") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @org.springframework.transaction.annotation.Transactional
    ApiResponse<Map<String,Long>> newOrder(HttpServletRequest req) {
        long actor=actors.requireUser(req);actors.requireCsrf(req);
        if(actor!=1 && actor!=2) throw BusinessException.forbidden();
        long id=jdbc.queryForObject("SELECT NEXT VALUE FOR demo_order_sequence",Long.class);
        jdbc.update("INSERT INTO trade_order(id,item_id,buyer_id,seller_id,status,completed_at) VALUES(?,10,1,2,'completed',?)",id,LocalDateTime.now(clock));
        return ApiResponse.ok(Map.of("orderId",id));
    }
    public record Login(Long userId) {}
    @PostMapping("/demo/session")
    ApiResponse<Map<String,Object>> login(@RequestBody Login input,HttpServletRequest req) {
        long id=Validation.id(input.userId());
        if(id!=1 && id!=2 && id!=3) throw BusinessException.invalid("演示账号为1、2、3");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM `user` WHERE id=? AND status='active'",Integer.class,id)!=1) throw BusinessException.forbidden();
        if(req.getSession(false)!=null) req.getSession(false).invalidate();
        var session=req.getSession(true);
        String token=UUID.randomUUID().toString();session.setAttribute(userKey,id);session.setAttribute(csrfKey,token);
        return ApiResponse.ok(Map.of("userId",id,"csrfToken",token));
    }
    @GetMapping("/demo/session")
    ApiResponse<Map<String,Object>> session(HttpServletRequest req) {
        long id=actors.requireUser(req);
        return ApiResponse.ok(Map.of("userId",id,"csrfToken",req.getSession(false).getAttribute(csrfKey)));
    }
    @PostMapping("/api/v1/uploads") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    ApiResponse<Map<String,String>> upload(@RequestParam MultipartFile file,@RequestParam String usage,HttpServletRequest req) {
        if(!"review".equals(usage) || file.isEmpty() || file.getSize()>5*1024*1024) throw BusinessException.invalid("演示返图需为不超过5MB的图片");
        long owner=actors.requireUser(req);
        String suffix;
        try(var stream=ImageIO.createImageInputStream(file.getInputStream())) {
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext()) throw new IOException("Unknown image format");
            var reader=readers.next();
            try {
                reader.setInput(stream);
                String format=reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                suffix=switch(format) {case "jpeg","jpg"->"jpg";case "png"->"png";default->throw new IOException("Unsupported format");};
                String original=file.getOriginalFilename()==null?"":file.getOriginalFilename().toLowerCase(java.util.Locale.ROOT);
                if(!(suffix.equals("jpg") && (original.endsWith(".jpg") || original.endsWith(".jpeg")) || suffix.equals("png") && original.endsWith(".png"))) throw new IOException("Extension mismatch");
                if((long)reader.getWidth(0)*reader.getHeight(0)>20000000L || reader.read(0)==null) throw new IOException("Invalid image dimensions");
            } finally {reader.dispose();}
        } catch(IOException|RuntimeException e) {throw new BusinessException(400,"INVALID_IMAGE","图片损坏、格式不支持或后缀不匹配");}
        String name=UUID.randomUUID()+"."+suffix;Path target=directory.resolve(name);
        try {
            Files.createDirectories(directory);file.transferTo(target);
            jdbc.update("INSERT INTO demo_upload(url,owner_id,`usage`) VALUES(?,?,'review')","/uploads/"+name,owner);
        } catch(Exception e) {
            try {Files.deleteIfExists(target);} catch(IOException ignored) { /* No business reference was created. */ }
            throw new BusinessException(503,"UPLOAD_UNAVAILABLE","图片保存失败，请稍后重试");
        }
        return ApiResponse.ok(Map.of("url","/uploads/"+name));
    }
    @GetMapping("/uploads/{name}")
    ResponseEntity<Resource> image(@PathVariable String name) {
        if(!name.matches("[a-f0-9-]+\\.(jpg|png)") || !Files.isRegularFile(directory.resolve(name))) throw new BusinessException(404,"IMAGE_NOT_FOUND","图片不存在");
        return ResponseEntity.ok().contentType(name.endsWith(".png")?MediaType.IMAGE_PNG:MediaType.IMAGE_JPEG).header("X-Content-Type-Options","nosniff").body(new FileSystemResource(directory.resolve(name)));
    }
}
