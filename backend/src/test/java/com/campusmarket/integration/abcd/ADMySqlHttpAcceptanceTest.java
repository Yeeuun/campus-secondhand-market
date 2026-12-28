package com.campusmarket.integration.abcd;

import com.campusmarket.CampusMarketApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.TaskScheduler;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in, real HTTP + MySQL. Only synthetic records are appended to the isolated test database. */
@EnabledIfEnvironmentVariable(named="AD_MYSQL_ACCEPTANCE", matches="true")
@ActiveProfiles("test")
@Import(ADMySqlHttpAcceptanceTest.NoScheduledWork.class)
@SpringBootTest(classes=CampusMarketApplication.class, webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"spring.sql.init.mode=never", "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "m01.mock-mail-enabled=true", "m01.smtp.enabled=false", "m01.mock-mailbox-dir=./target/ad-mysql-mailbox",
        "campusmarket.upload-dir=./target/ad-mysql-uploads", "m05.risk.enabled=true", "m10.local-model.mode=success",
        "m04.order.enabled=true", "d.scheduler.enabled=false"})
class ADMySqlHttpAcceptanceTest {
    /** Do not scan or update unrelated test-database rows through scheduled jobs. */
    @TestConfiguration static class NoScheduledWork {
        @Bean TaskScheduler taskScheduler() { return org.mockito.Mockito.mock(TaskScheduler.class); }
    }
    private static final String URL = "jdbc:mysql://127.0.0.1:3306/campus_market_cross_test?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";
    private static final String SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        String user=System.getenv("AD_MYSQL_USERNAME"), password=System.getenv("AD_MYSQL_PASSWORD");
        if(user==null || user.isBlank() || ((password==null || password.isEmpty()) && System.getenv("M07_MYSQL_URL")==null))
            throw new IllegalStateException("Dedicated isolated MySQL credentials required");
        properties.add("spring.datasource.url", () -> URL);
        properties.add("spring.datasource.username", () -> user);
        properties.add("spring.datasource.password", () -> password==null?"":password);
        properties.add("m01.verification-secret", () -> SECRET);
        String localUrl=System.getenv("M07_MYSQL_URL");
        if(localUrl!=null) {
            if(!localUrl.matches("jdbc:mysql://127\\.0\\.0\\.1:33080/campus_market_m07_http\\?.*"))
                throw new IllegalStateException("M07 acceptance requires the dedicated local database");
            properties.add("spring.datasource.url", () -> localUrl);
            properties.add("server.address", () -> "127.0.0.1");
            properties.add("m10.local-model.mode", () -> System.getenv().getOrDefault("M07_MODEL_MODE","success"));
        }
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    private class Session {
        final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String csrf, header;
        JsonNode request(String method,String path,String content,String type,int expected) throws Exception {
            var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path));
            if(csrf!=null) builder.header(header,csrf);
            if(type!=null) builder.header("Content-Type",type);
            builder.method(method,content==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(content,StandardCharsets.ISO_8859_1));
            var response=client.send(builder.build(),HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(expected,response.statusCode(),method+" "+path);
            return json.readTree(response.body());
        }
        JsonNode get(String path,int status) throws Exception { return request("GET",path,null,null,status); }
        JsonNode write(String method,String path,Map<String,?> body,int status) throws Exception {
            // Preserve UTF-8 JSON while the low-level body also supports binary multipart.
            String encoded=new String(json.writeValueAsBytes(body),StandardCharsets.ISO_8859_1);
            return request(method,path,encoded,"application/json",status);
        }
        void refresh() throws Exception {
            JsonNode data=get("/auth/csrf",200).path("data");
            csrf=data.path("token").asText(); header=data.path("headerName").asText();
        }
        long login(String email) throws Exception {
            refresh(); write("POST","/auth/code",Map.of("email",email),200);
            String filename=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(email.getBytes(StandardCharsets.UTF_8)));
            String mail=Files.readString(Path.of("target/ad-mysql-mailbox",filename+".txt"));
            String code=mail.lines().filter(s->s.startsWith("Code: ")).findFirst().orElseThrow().substring(6);
            JsonNode data=write("POST","/auth/login",Map.of("email",email,"code",code),200).path("data");
            csrf=null; refresh(); return data.path("userId").asLong();
        }
        String upload() throws Exception {
            String boundary="ad-"+UUID.randomUUID();
            byte[] png=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
            String body="--"+boundary+"\r\nContent-Disposition: form-data; name=\"usage\"\r\n\r\nreview\r\n--"+boundary+
                "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"review.png\"\r\nContent-Type: image/png\r\n\r\n"+
                new String(png,StandardCharsets.ISO_8859_1)+"\r\n--"+boundary+"--\r\n";
            return request("POST","/uploads",body,"multipart/form-data; boundary="+boundary,201).path("data").path("url").asText();
        }
    }
    private long insert(String sql,Object... args) {
        var keys=new GeneratedKeyHolder();
        jdbc.update(connection->{ var statement=connection.prepareStatement(sql,new String[]{"id"});
            for(int i=0;i<args.length;i++) statement.setObject(i+1,args[i]); return statement; },keys);
        return keys.getKey().longValue();
    }
    @Test
    @EnabledIfEnvironmentVariable(named="M07_MYSQL_URL", matches="jdbc:mysql://127\\.0\\.0\\.1:33080/campus_market_m07_http\\?.*")
    void reportAuditAndScoredReview() throws Exception {
        assertEquals("campus_market_m07_http",jdbc.queryForObject("SELECT DATABASE()",String.class));
        String mode=System.getenv().getOrDefault("M07_MODEL_MODE","success");
        String tag=UUID.randomUUID().toString().replace("-", "").substring(0,16);
        var buyer=new Session(); var seller=new Session();
        long a=buyer.login("m07-"+tag+"-a@mail.szpu.edu.cn");
        long b=seller.login("m07-"+tag+"-b@mail.szpu.edu.cn");
        long category=jdbc.queryForObject("SELECT id FROM category ORDER BY id LIMIT 1",Long.class);
        long item=insert("INSERT INTO item(seller_id,category_id,title,price,`condition`,status,audit_status) VALUES(?,?,?,25,2,'on_sale','approved')",b,category,"M07 "+tag);
        long order=insert("INSERT INTO trade_order(item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,completed_at) VALUES(?,?,25,'',?,?,'completed',NOW(),'test',NOW())",item,"M07 "+tag,a,b);
        long review=buyer.write("POST","/reviews",Map.of("orderId",order,"level","good","content","M07本地MySQL已计分评价","images",List.of()),201).path("data").path("id").asLong();
        assertTrue(review>0);
        assertEquals(102,buyer.get("/users/"+b+"/credit",200).path("data").path("score").asInt());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM credit_score_log WHERE source_type='review' AND ref_id=? AND delta=2 AND is_void=0",Integer.class,review));
        var body=Map.of("targetType","item","targetId",item,"reason","false_information","description","M07真实HTTP送审验收");
        long start=System.nanoTime();
        var first=buyer.write("POST","/reports",body,201).path("data");
        long elapsed=(System.nanoTime()-start)/1_000_000;
        long report=first.path("id").asLong();
        assertTrue(report>0); assertTrue(elapsed<2000);
        var duplicate=buyer.write("POST","/reports",body,201).path("data");
        assertEquals(report,duplicate.path("id").asLong());
        assertTrue(duplicate.path("duplicate").asBoolean());
        String expected="timeout".equals(mode)?"degraded":"success";
        long deadline=System.nanoTime()+15_000_000_000L;
        while(System.nanoTime()<deadline && jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='report' AND target_id=? AND status=?",Integer.class,report,expected)==0) Thread.sleep(100);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM ai_audit_record WHERE target_type='report' AND target_id=?",Integer.class,report));
        var audit=jdbc.queryForMap("SELECT id,status,suggestion,summary,source_key FROM ai_audit_record WHERE target_type='report' AND target_id=?",report);
        assertEquals(expected,audit.get("status"));
        assertEquals("report-submit-"+report,audit.get("source_key"));
        if("timeout".equals(mode)) { assertEquals("manual_review",audit.get("suggestion")); assertTrue(audit.get("summary").toString().contains("超时")); }
        assertEquals("pending",jdbc.queryForObject("SELECT status FROM report WHERE id=?",String.class,report));
        var result=Map.of("mode",mode,"reportId",report,"reviewId",review,"reviewRecipient",b,"score",102,"reportResponseMs",elapsed,"audit",audit,"database","campus_market_m07_http","mysqlPort",33080);
        Files.writeString(Path.of("target/m07-mysql-"+mode+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(result));
        System.out.println("M07 MySQL HTTP: "+json.writeValueAsString(result));
    }
    @Test void isolatedCreditProfileChatAndBlock() throws Exception {
        assertEquals("campus_market_cross_test",jdbc.queryForObject("SELECT DATABASE()",String.class));
        String tag=UUID.randomUUID().toString().replace("-", "").substring(0,16);
        var buyer=new Session(); var seller=new Session(); var anonymous=new Session();
        long a=buyer.login("ad-"+tag+"-a@mail.szpu.edu.cn"), b=seller.login("ad-"+tag+"-b@mail.szpu.edu.cn");
        assertTrue(a>0 && b>0 && a!=b);
        anonymous.get("/users/"+b+"/credit",401); anonymous.get("/users/me/credit-logs",401);
        long category=jdbc.queryForObject("SELECT id FROM category ORDER BY id LIMIT 1",Long.class);
        long item=insert("INSERT INTO item(seller_id,category_id,title,price,`condition`,status,audit_status) VALUES(?,?,?,25,2,'on_sale','approved')",b,category,"A-D "+tag);
        long order=insert("INSERT INTO trade_order(item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,completed_at) VALUES(?,?,25,'',?,?,'completed',NOW(),'test',NOW())",item,"A-D "+tag,a,b);
        String image=buyer.upload();
        buyer.write("POST","/reviews",Map.of("orderId",order,"level","good","content","联调评价","images",List.of(image)),201);
        assertEquals(102,buyer.get("/users/"+b+"/credit",200).path("data").path("score").asInt());
        assertEquals(1,seller.get("/users/me/credit-logs",200).path("data").path("total").asInt());
        assertEquals(0,buyer.get("/users/me/credit-logs?userId="+b,200).path("data").path("total").asInt());
        JsonNode review=buyer.get("/users/"+b+"/profile",200).path("data").path("reviews").path("items").get(0);
        assertEquals(image,review.path("images").get(0).asText()); assertFalse(review.has("email"));
        buyer.write("POST","/reports",Map.of("targetType","user","targetId",b,"reason","other"),201);
        for(int score:List.of(59,60)) {
            jdbc.update("UPDATE `user` SET credit_score=? WHERE id=?",score,b);
            JsonNode summary=buyer.get("/users/"+b+"/credit",200).path("data");
            assertEquals(score,summary.path("score").asInt()); assertEquals(score<60,summary.path("lowCredit").asBoolean());
        }
        jdbc.update("UPDATE `user` SET credit_score=59 WHERE id=?",b);
        long thread=buyer.write("POST","/conversations",Map.of("itemId",item),200).path("data").path("id").asLong();
        for(int i=0;i<3;i++) buyer.write("POST","/conversations/"+thread+"/messages",Map.of("content","请问站外联系方便吗 "+i),200);
        boolean notice=false;
        for(int i=0;i<60 && !notice;i++) {
            JsonNode messages=buyer.get("/conversations/"+thread+"/messages",200).path("data").path("items");
            for(JsonNode message:messages) if(message.path("riskNotice").asBoolean()) notice=true;
            if(!notice) Thread.sleep(250);
        }
        assertTrue(notice,"M05 local-model risk notice");
        assertTrue(buyer.get("/users/"+b+"/credit",200).path("data").path("lowCredit").asBoolean());
        buyer.write("POST","/blocks",Map.of("blockedId",b),200);
        for(Session actor:List.of(buyer,seller)) {
            assertTrue(actor.get("/conversations/"+thread+"/messages",200).path("data").path("conversation").path("readOnly").asBoolean());
            assertEquals("USER_BLOCKED",actor.write("POST","/conversations/"+thread+"/messages",Map.of("content","你好"),409).path("code").asText());
        }
        buyer.get("/users/"+b+"/credit",200); buyer.get("/users/"+b+"/profile",200);
    }
}
