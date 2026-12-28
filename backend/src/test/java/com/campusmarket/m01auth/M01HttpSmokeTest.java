package com.campusmarket.m01auth;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import static org.assertj.core.api.Assertions.*;

/** Real embedded Tomcat and HTTP cookie jar, H2 database, real local-file Mock delivery. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.address=127.0.0.1", "spring.datasource.url=jdbc:h2:mem:m01http;MODE=MySQL;DB_CLOSE_DELAY=-1"})
@ActiveProfiles("test")
@ContextConfiguration(initializers = H2OnlyTestDatabaseGuard.class)
class M01HttpSmokeTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.mail.javamail.JavaMailSender smtpTransport;
    @Test void smtpTransportKeepsTlsAndFiniteTimeouts() {
        assertThat(smtpTransport).isInstanceOf(org.springframework.mail.javamail.JavaMailSenderImpl.class);
        var configured=(org.springframework.mail.javamail.JavaMailSenderImpl)smtpTransport;
        assertThat(configured.getDefaultEncoding()).isEqualTo("UTF-8");
        var settings=configured.getJavaMailProperties();
        assertThat(settings.getProperty("mail.smtp.ssl.enable")).isEqualTo("true");
        assertThat(settings.getProperty("mail.smtp.ssl.checkserveridentity")).isEqualTo("true");
        assertThat(settings.getProperty("mail.smtp.connectiontimeout")).isEqualTo("3000");
        assertThat(settings.getProperty("mail.smtp.timeout")).isEqualTo("5000");
        assertThat(settings.getProperty("mail.smtp.writetimeout")).isEqualTo("5000");
    }
    @Test void actualHttpCookiesCsrfLoginProfileLogout() throws Exception {
        CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        HttpClient client=HttpClient.newBuilder().cookieHandler(cookies).build();
        String base="http://127.0.0.1:"+port;
        var initial=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(initial.statusCode()).isEqualTo(200);
        String setCookie=String.join(";",initial.headers().allValues("set-cookie"));
        assertThat(setCookie).contains("HttpOnly","SameSite=Lax");
        String before=cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID")).findFirst().orElseThrow().getValue();
        String token=json.readTree(initial.body()).at("/data/token").asText();
        String email="http-test@mail.szpu.edu.cn";
        var sent=send(client,base,"/api/v1/auth/code","POST",json.writeValueAsString(java.util.Map.of("email",email)),token);
        assertThat(sent.statusCode()).isEqualTo(200); assertThat(sent.body()).doesNotContain("code_digest");
        String filename=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(email.getBytes(StandardCharsets.UTF_8)))+".txt";
        String code=Files.readAllLines(Path.of("target/test-mailbox").resolve(filename)).stream().filter(l -> l.startsWith("Code: ")).findFirst().orElseThrow().substring(6);
        var login=send(client,base,"/api/v1/auth/login","POST",json.writeValueAsString(java.util.Map.of("email",email,"code",code)),token);
        assertThat(login.statusCode()).isEqualTo(200); assertThat(login.body()).doesNotContain(email,code);
        String after=cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID")).findFirst().orElseThrow().getValue();
        assertThat(after).isNotEqualTo(before);
        var me=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/users/me")).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(me.statusCode()).isEqualTo(200); assertThat(json.readTree(me.body()).at("/data/nickname").asText()).isEqualTo("http-test");
        var denied=send(client,base,"/api/v1/users/me","PATCH","{\"nickname\":\"HTTP test\"}",null);
        assertThat(denied.statusCode()).isEqualTo(403);
        var fresh=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());
        token=json.readTree(fresh.body()).at("/data/token").asText();
        assertThat(send(client,base,"/api/v1/auth/logout","POST","{}",token).statusCode()).isEqualTo(200);
        assertThat(client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/users/me")).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
    }
    private HttpResponse<String> send(HttpClient client,String base,String path,String method,String body,String token) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(base+path)).header("Content-Type","application/json");
        if(token!=null) request.header("X-CSRF-TOKEN",token);
        return client.send(request.method(method,HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
}
