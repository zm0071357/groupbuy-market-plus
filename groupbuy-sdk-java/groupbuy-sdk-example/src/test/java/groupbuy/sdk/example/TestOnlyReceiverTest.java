package groupbuy.sdk.example;

import groupbuy.sdk.client.GroupBuyClient;
import groupbuy.sdk.server.notify.TradeNotificationHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.jupiter.api.Assertions.*;

class TestOnlyReceiverTest {
    @Test void signedSimulationCanNeverReachProductionHandler() throws Exception {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        try (var context = SpringApplication.run(ExampleApplication.class,"--spring.profiles.active=test-notify",
                "--server.port=0","--GROUPBUY_MALL_ID=demo","--GROUPBUY_WEBHOOK_KEY="+Base64.getEncoder().encodeToString(key))) {
            assertTrue(context.getBeansOfType(GroupBuyClient.class).isEmpty());
            assertTrue(context.getBeansOfType(TradeNotificationHandler.class).isEmpty());
            String root = "http://127.0.0.1:"+context.getEnvironment().getProperty("local.server.port")+"/groupbuy/trade/";
            String time = String.valueOf(Instant.now().getEpochSecond());
            String raw = """
                    {"type":"TEST_ONLY","eventId":"TEST_RUN_1","mallId":"demo","scenario":"REPEAT_SUCCESS",
                    "action":"TEAM_COMPLETED","orders":["TEST_RUN_A","TEST_RUN_B"]}
                    """;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            String signature = HexFormat.of().formatHex(mac.doFinal(
                    ("GROUPBUY_TEST_V1\n"+time+"\n"+raw).getBytes(StandardCharsets.UTF_8)));
            var builder = HttpRequest.newBuilder().header("X-GroupBuy-Test","v1").header("X-GroupBuy-Event-Id","TEST_RUN_1")
                    .header("Content-Type","application/json").header("X-GroupBuy-Signature",signature)
                    .header("X-GroupBuy-Timestamp",time).POST(HttpRequest.BodyPublishers.ofString(raw));
            var http = HttpClient.newHttpClient();
            for (int i=0;i<2;i++) {
                var reply=http.send(builder.uri(URI.create(root+"test-notify")).build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(200,reply.statusCode());
                assertEquals("test-success",reply.body());
            }
            assertEquals(404,http.send(builder.uri(URI.create(root+"notify")).build(),HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(1,context.getBean(TestInbox.class).size());
        }
    }
}
