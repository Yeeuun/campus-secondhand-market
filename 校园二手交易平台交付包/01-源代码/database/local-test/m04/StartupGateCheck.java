import com.campusmarket.CampusMarketApplication;
import java.net.URI;
import java.net.http.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
public class StartupGateCheck {
  public static void main(String[] args) throws Exception {
    try (var context = new SpringApplicationBuilder(CampusMarketApplication.class)
        .properties("spring.datasource.url=" + System.getenv("DB_URL"),
                    "spring.datasource.username=" + System.getenv("DB_USERNAME"),
                    "spring.datasource.password=" + System.getenv("DB_PASSWORD"))
        .run("--server.port=0")) {
      int port = ((WebServerApplicationContext) context).getWebServer().getPort();
      var client = HttpClient.newHttpClient();
      int health = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/health")).GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode();
      int orders = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/orders")).GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode();
      var detail = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/orders/1")).GET().build(), HttpResponse.BodyHandlers.ofString());
      JsonNode body = new ObjectMapper().readTree(detail.body());
      if (health != 200 || orders != 503 || detail.statusCode() != 503 || !"ORDER_UNAVAILABLE".equals(body.path("code").asText()))
        throw new AssertionError("health="+health+", orders="+orders+", detail="+detail.statusCode()+"/"+body.path("code").asText());
      System.out.println("PASS: default startup health=200 orders=503 detail=503/ORDER_UNAVAILABLE");
    }
  }
}
